/*
 * AndroidTvCursor.cpp, part of VCMI engine
 *
 * Authors: listed in file AUTHORS in main folder
 *
 * License: GNU General Public License v2.0 or later
 * Full text of license available in license.txt file, in main folder
 *
 */
#include "StdInc.h"
#include "helper.h"
#include "android/androidutils.h"

#include <android/keycodes.h>
#include <QElapsedTimer>
#include <QPainter>
#include <QPointer>
#include <QStyleHints>
#include <QWindow>

struct AndroidTvKeyEvent final : QEvent
{
	static inline const auto eventType = static_cast<QEvent::Type>(QEvent::registerEventType());

	AndroidTvKeyEvent(int key, bool down)
		: QEvent(eventType)
		, key(key)
		, down(down)
	{
	}

	const int key;
	const bool down;
};

class AndroidTvPointer final : public QWidget
{
public:
	static QImage loadSystemArrow()
	{
		const auto data = QJNI_OBJECT_CLASS::callStaticObjectMethod("eu/vcmi/vcmi/TvQtInput", "getTvPointerArrow", "()[B");
		QImage image;
		if(!data.isValid())
			return image;

		android::withJniEnv([&](JNIEnv * env)
		{
			auto bytes = data.object<jbyteArray>();
			const auto length = env->GetArrayLength(bytes);
			QByteArray png(length, Qt::Uninitialized);
			env->GetByteArrayRegion(bytes, 0, length, reinterpret_cast<jbyte *>(png.data()));
			image.loadFromData(png, "PNG");
		});
		return image;
	}

	AndroidTvPointer(QWidget * parent, const QImage & arrow)
		: QWidget(parent)
		, systemArrow(arrow)
	{
		setAttribute(Qt::WA_TransparentForMouseEvents);
		setAttribute(Qt::WA_NoSystemBackground);
		setFocusPolicy(Qt::NoFocus);
	}

	bool scrolling = false;

	QPoint hotSpot(int size) const
	{
		if(scrolling)
			return QPoint(size / 2, size / 2);
		// Android pointer_arrow_icon uses a 4.5 x 3.5 dp hotspot on a 24 dp canvas.
		if(!systemArrow.isNull())
			return (QPointF(4.5, 3.5) * size / 24).toPoint();
		return QPoint(size / 12, size / 12);
	}

private:
	const QImage systemArrow;

	void paintEvent(QPaintEvent *) override
	{
		QPainter painter(this);
		if(!scrolling && !systemArrow.isNull())
		{
			painter.setRenderHint(QPainter::SmoothPixmapTransform);
			painter.drawImage(rect(), systemArrow);
			return;
		}

		painter.setRenderHint(QPainter::Antialiasing);
		painter.scale(width() / 24., height() / 24.);
		painter.setPen(QPen(Qt::white, 1.0, Qt::SolidLine, Qt::RoundCap, Qt::RoundJoin));
		painter.setBrush(Qt::black);
		static const QPoint arrow[] = {{2, 2}, {3, 20}, {8, 15}, {12, 23}, {16, 21}, {12, 13}, {20, 13}};
		static const QPoint scroll[] = {{12, 1}, {18, 8}, {14, 8}, {14, 16}, {18, 16}, {12, 23}, {6, 16}, {10, 16}, {10, 8}, {6, 8}};
		if(scrolling)
			painter.drawPolygon(scroll, std::size(scroll));
		else
			painter.drawPolygon(arrow, std::size(arrow));
	}
};

class AndroidTvCursor final : public QObject
{
	QWidget * const root;
	std::function<void()> back;
	const QImage systemArrow = AndroidTvPointer::loadSystemArrow();
	QPointer<AndroidTvPointer> pointer;
	QPointer<QWidget> target;
	QPoint position;
	QPoint direction;
	QTimer movement;
	QTimer hold;
	QElapsedTimer elapsed;
	QElapsedTimer lastClick;
	QPointer<QWidget> lastClickedWidget;
	bool usingRemote = true;
	qint64 lastMove = 0;
	double remainder = 0;
	bool dragging = false;
	bool scrolling = false;

	QWidget * currentWindow() const
	{
		if(auto * popup = QApplication::activePopupWidget())
			return popup;
		if(auto * modal = QApplication::activeModalWidget())
			return modal;
		if(auto * active = QApplication::activeWindow())
			return active;
		return root;
	}

	void refresh()
	{
		auto * window = currentWindow();
		if(!window->isVisible() || window->size().isEmpty())
			return;

		if(!pointer || target != window)
		{
			reset();
			target = window;
			position = window->rect().center();
			if(pointer)
				pointer->setParent(window);
			else
				pointer = new AndroidTvPointer(window, systemArrow);
		}

		position.setX(qBound(0, position.x(), window->width() - 1));
		position.setY(qBound(0, position.y(), window->height() - 1));
		const int size = std::max(24, root->height() / 24);
		if(pointer->scrolling != scrolling)
		{
			pointer->scrolling = scrolling;
			pointer->update();
		}
		pointer->setGeometry(QRect(position - pointer->hotSpot(size), QSize(size, size)));
		pointer->setVisible(usingRemote);
		if(usingRemote)
			pointer->raise();
	}

	void mouse(QEvent::Type type)
	{
		if(!target || !target->windowHandle())
			return;

		// Let Qt route to the actual child, including item viewports and mouse grabs.
		const auto button = type == QEvent::MouseMove ? Qt::NoButton : Qt::LeftButton;
		const bool pressed = dragging || type == QEvent::MouseButtonPress || type == QEvent::MouseButtonDblClick;
		const auto buttons = pressed ? Qt::LeftButton : Qt::NoButton;
		QMouseEvent event(type, position, position, target->mapToGlobal(position), button, buttons, Qt::NoModifier);
		QCoreApplication::sendEvent(target->windowHandle(), &event);
	}

	void release()
	{
		dragging = false;
		mouse(QEvent::MouseButtonRelease);
	}

	void reset()
	{
		movement.stop();
		lastClick.invalidate();
		hold.stop();
		scrolling = false;
		if(dragging)
			release();
	}

	void movePointer(int distance)
	{
		position += direction * distance;
		refresh();
		mouse(QEvent::MouseMove);
	}

	void wheel(QPoint steps)
	{
		if(!target || !target->windowHandle())
			return;
		QWheelEvent event(position, target->mapToGlobal(position), QPoint(), steps * 120, Qt::NoButton,
			Qt::NoModifier, Qt::NoScrollPhase, false);
		QCoreApplication::sendEvent(target->windowHandle(), &event);
	}

	void goBack()
	{
		if(scrolling || dragging || hold.isActive())
			reset();
		else if(target && target != root)
			target->close();
		else
			back();
	}

	void select(bool down)
	{
		if(down)
		{
			movement.stop();
			if(scrolling)
				scrolling = false;
			else
				hold.start();
		}
		else if(dragging)
			release();
		else if(hold.isActive() && target)
		{
			hold.stop();
			auto * widget = target->childAt(position);
			if(!widget)
				widget = target;
			if(lastClickedWidget == widget && lastClick.isValid() && lastClick.elapsed() < QApplication::doubleClickInterval())
			{
				lastClick.invalidate();
				mouse(QEvent::MouseButtonDblClick);
			}
			else
			{
				lastClickedWidget = widget;
				lastClick.start();
				mouse(QEvent::MouseButtonPress);
			}
			release();
		}
	}

	void handleKey(int key, bool down)
	{
		if(down && key != AKEYCODE_DPAD_CENTER)
			lastClick.invalidate();

		switch(key)
		{
			case AKEYCODE_DPAD_LEFT:
				return move(QPoint(-1, 0), down);
			case AKEYCODE_DPAD_RIGHT:
				return move(QPoint(1, 0), down);
			case AKEYCODE_DPAD_UP:
				return move(QPoint(0, -1), down);
			case AKEYCODE_DPAD_DOWN:
				return move(QPoint(0, 1), down);
			case AKEYCODE_PAGE_UP:
			case AKEYCODE_PAGE_DOWN:
				if(down)
					wheel(QPoint(0, key == AKEYCODE_PAGE_UP ? 1 : -1));
				break;
			case AKEYCODE_BACK:
				if(down)
					goBack();
				break;
			case AKEYCODE_DPAD_CENTER:
				select(down);
				break;
			case AKEYCODE_UNKNOWN:
				reset();
				break;
		}
	}

	void move(QPoint step, bool down)
	{
		if(!down)
		{
			if(step == direction)
				movement.stop();
			return;
		}

		direction = step;
		if(scrolling)
		{
			movement.start(150);
			wheel(-step);
			return;
		}

		if(hold.isActive())
		{
			hold.stop();
			dragging = true;
			mouse(QEvent::MouseButtonPress);
		}
		elapsed.start();
		lastMove = 0;
		remainder = 0;
		movement.start(16);
		movePointer(std::max(1, root->height() / 180));
	}

	void advance()
	{
		if(scrolling)
		{
			wheel(-direction);
			return;
		}

		// A tap moves one step. Cap the elapsed time after a stalled frame.
		constexpr int tapDelayMs = 120;
		const auto heldMs = elapsed.elapsed() - tapDelayMs;
		if(heldMs <= 0)
			return;

		const auto deltaMs = std::min<qint64>(heldMs - lastMove, 50);
		lastMove = heldMs;
		const double speed = std::min(1.3, 0.18 + heldMs / 650.0);
		remainder += root->height() * speed * deltaMs / 1000.0;
		const int distance = static_cast<int>(remainder);
		remainder -= distance;
		if(distance > 0)
			movePointer(distance);
	}

	bool eventFilter(QObject * watched, QEvent * event) override
	{
		if(event->type() == AndroidTvKeyEvent::eventType)
		{
			const auto * key = static_cast<AndroidTvKeyEvent *>(event);
			if(key->down && key->key != AKEYCODE_UNKNOWN && key->key != AKEYCODE_BACK)
				usingRemote = true;
			refresh();
			handleKey(key->key, key->down);
			refresh();
			return true;
		}

		switch(event->type())
		{
			case QEvent::Show:
			case QEvent::Resize:
			case QEvent::WindowActivate:
			case QEvent::Hide:
				if(auto * widget = qobject_cast<QWidget *>(watched); widget && widget->isWindow())
					QTimer::singleShot(0, this, &AndroidTvCursor::refresh);
				break;
			case QEvent::ApplicationStateChange:
				if(QGuiApplication::applicationState() != Qt::ApplicationActive)
					reset();
				else
					QTimer::singleShot(0, this, [this]()
					{
						refresh();
						currentWindow()->update();
					});
				break;
			case QEvent::MouseButtonPress:
			case QEvent::MouseMove:
				if(usingRemote && event->spontaneous() && qobject_cast<QWindow *>(watched)
					&& static_cast<QMouseEvent *>(event)->source() == Qt::MouseEventNotSynthesized)
				{
					usingRemote = false;
					reset();
					if(pointer)
						pointer->hide();
				}
				break;
			case QEvent::KeyPress:
			case QEvent::KeyRelease:
				if(auto * key = static_cast<QKeyEvent *>(event); key->key() == Qt::Key_Back)
				{
					refresh();
					if(event->type() == QEvent::KeyPress && !key->isAutoRepeat())
						goBack();
					refresh();
					return true;
				}
				break;
			default:
				break;
		}
		return false;
	}

public:
	AndroidTvCursor(QWidget * window, std::function<void()> back)
		: QObject(window)
		, root(window)
		, back(std::move(back))
	{
		movement.setTimerType(Qt::PreciseTimer);
		connect(&movement, &QTimer::timeout, this, &AndroidTvCursor::advance);
		hold.setSingleShot(true);
		hold.setInterval(QApplication::styleHints()->mousePressAndHoldInterval());
		connect(&hold, &QTimer::timeout, this, [this]()
		{
			scrolling = true;
			refresh();
		});
		qApp->installEventFilter(this);
		QTimer::singleShot(0, this, &AndroidTvCursor::refresh);
	}
};

extern "C" JNIEXPORT void JNICALL Java_eu_vcmi_vcmi_TvQtInput_handleKey(JNIEnv *, jobject, jint key, jboolean down)
{
	if(qApp)
		QCoreApplication::postEvent(qApp, new AndroidTvKeyEvent(key, down));
}

void Helper::installAndroidTvCursor(QWidget * window, std::function<void()> back)
{
	new AndroidTvCursor(window, std::move(back));
	RUN_ON_ANDROID_MAIN_THREAD([]()
	{
		QT_ACTIVITY.callMethod<void>("enableTvCursor");
	});
}
