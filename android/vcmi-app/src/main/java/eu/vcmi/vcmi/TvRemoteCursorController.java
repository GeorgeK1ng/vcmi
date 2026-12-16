package eu.vcmi.vcmi;

import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

final class TvRemoteCursorController
{
	private static final int CURSOR_STEPS_PER_SCREEN = 40;
	private static final int MAX_REPEAT_ACCELERATION = 4;

	private final View target;
	private final boolean enabled;
	private float cursorX;
	private float cursorY;
	private boolean cursorInitialized;
	private boolean primaryButtonPressed;

	TvRemoteCursorController(final Context context, final View target)
	{
		this.target = target;
		final UiModeManager uiModeManager = (UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
		enabled = uiModeManager != null && uiModeManager.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION;
	}

	boolean dispatchKeyEvent(final KeyEvent event)
	{
		if (!enabled || !isTvRemoteEvent(event))
			return false;

		switch (event.getKeyCode())
		{
		case KeyEvent.KEYCODE_DPAD_LEFT:
			return moveCursor(event, -1, 0);
		case KeyEvent.KEYCODE_DPAD_RIGHT:
			return moveCursor(event, 1, 0);
		case KeyEvent.KEYCODE_DPAD_UP:
			return moveCursor(event, 0, -1);
		case KeyEvent.KEYCODE_DPAD_DOWN:
			return moveCursor(event, 0, 1);
		case KeyEvent.KEYCODE_DPAD_CENTER:
		case KeyEvent.KEYCODE_ENTER:
		case KeyEvent.KEYCODE_NUMPAD_ENTER:
			return clickCursor(event);
		default:
			return false;
		}
	}

	void releasePressedButton()
	{
		if (!primaryButtonPressed)
			return;

		primaryButtonPressed = false;
		if (initializeCursor())
		{
			final long eventTime = SystemClock.uptimeMillis();
			dispatchMouseButtonEvent(eventTime, eventTime, false);
		}
	}

	private boolean moveCursor(final KeyEvent event, final int directionX, final int directionY)
	{
		if (event.getAction() == KeyEvent.ACTION_UP)
			return true;
		if (event.getAction() != KeyEvent.ACTION_DOWN || !initializeCursor())
			return false;

		final float baseStep = Math.max(1, Math.min(target.getWidth(), target.getHeight()) / CURSOR_STEPS_PER_SCREEN);
		final float acceleration = Math.min(1 + event.getRepeatCount() / 4, MAX_REPEAT_ACCELERATION);
		cursorX = clamp(cursorX + directionX * baseStep * acceleration, 0, target.getWidth() - 1);
		cursorY = clamp(cursorY + directionY * baseStep * acceleration, 0, target.getHeight() - 1);

		dispatchMouseEvent(event, MotionEvent.ACTION_HOVER_MOVE, 0);
		return true;
	}

	private boolean clickCursor(final KeyEvent event)
	{
		if (!initializeCursor())
			return false;

		if (event.getAction() == KeyEvent.ACTION_DOWN)
		{
			if (primaryButtonPressed)
				return true;
			primaryButtonPressed = true;
			dispatchMouseButtonEvent(event, true);
			return true;
		}

		if (event.getAction() == KeyEvent.ACTION_UP)
		{
			if (!primaryButtonPressed)
				return true;
			primaryButtonPressed = false;
			dispatchMouseButtonEvent(event, false);
			return true;
		}

		return false;
	}

	private boolean isTvRemoteEvent(final KeyEvent event)
	{
		final InputDevice device = event.getDevice();
		final int deviceSources = device == null ? event.getSource() : device.getSources();
		if (hasSource(deviceSources, InputDevice.SOURCE_GAMEPAD) || hasSource(deviceSources, InputDevice.SOURCE_JOYSTICK))
			return false;

		return event.isFromSource(InputDevice.SOURCE_DPAD) || hasSource(deviceSources, InputDevice.SOURCE_DPAD);
	}

	private boolean initializeCursor()
	{
		if (target.getWidth() <= 0 || target.getHeight() <= 0)
			return false;

		if (!cursorInitialized)
		{
			cursorX = target.getWidth() / 2.0f;
			cursorY = target.getHeight() / 2.0f;
			cursorInitialized = true;
		}
		else
		{
			cursorX = clamp(cursorX, 0, target.getWidth() - 1);
			cursorY = clamp(cursorY, 0, target.getHeight() - 1);
		}

		return true;
	}

	private void dispatchMouseButtonEvent(final KeyEvent event, final boolean pressed)
	{
		dispatchMouseButtonEvent(event.getDownTime(), event.getEventTime(), pressed);
	}

	private void dispatchMouseButtonEvent(final long downTime, final long eventTime, final boolean pressed)
	{
		final int action = pressed ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_UP;
		final MotionEvent mouseEvent = createMouseEvent(downTime, eventTime, action, pressed ? MotionEvent.BUTTON_PRIMARY : 0, 0, 0);
		target.dispatchTouchEvent(mouseEvent);
		mouseEvent.recycle();
	}

	private void dispatchMouseEvent(final KeyEvent event, final int action, final int buttonState)
	{
		final MotionEvent mouseEvent = createMouseEvent(event.getDownTime(), event.getEventTime(), action, buttonState, event.getMetaState(), event.getDeviceId());
		target.dispatchGenericMotionEvent(mouseEvent);
		mouseEvent.recycle();
	}

	private MotionEvent createMouseEvent(final long downTime, final long eventTime, final int action, final int buttonState, final int metaState, final int deviceId)
	{
		final MotionEvent.PointerProperties properties = new MotionEvent.PointerProperties();
		properties.id = 0;
		properties.toolType = MotionEvent.TOOL_TYPE_MOUSE;

		final MotionEvent.PointerCoords coordinates = new MotionEvent.PointerCoords();
		coordinates.x = cursorX;
		coordinates.y = cursorY;
		coordinates.pressure = buttonState == 0 ? 0 : 1;
		coordinates.size = 1;

		return MotionEvent.obtain(
			downTime, eventTime, action, 1,
			new MotionEvent.PointerProperties[] { properties },
			new MotionEvent.PointerCoords[] { coordinates },
			metaState, buttonState, 1, 1,
			deviceId, 0, InputDevice.SOURCE_MOUSE, 0);
	}

	private static float clamp(final float value, final float minimum, final float maximum)
	{
		return Math.max(minimum, Math.min(value, maximum));
	}

	private static boolean hasSource(final int sources, final int source)
	{
		return (sources & source) == source;
	}
}
