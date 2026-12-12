/*
 * ScrollableMessageBox.cpp, part of VCMI engine
 *
 * Authors: listed in file AUTHORS in main folder
 *
 * License: GNU General Public License v2.0 or later
 * Full text of license available in license.txt file, in main folder
 */

#include "StdInc.h"
#include "ScrollableMessageBox.h"
#include "ui_ScrollableMessageBox.h"

#include "../vcmiqt/MessageBox.h"

ScrollableMessageBox::ScrollableMessageBox(QWidget * parent, const QString & title, const QString & text)
	: QDialog(parent)
	, ui(std::make_unique<Ui::ScrollableMessageBox>())
{
	ui->setupUi(this);
	setWindowTitle(title);
	setWindowFlag(Qt::WindowContextHelpButtonHint, false);

	ui->iconLabel->setPixmap(style()->standardIcon(QStyle::SP_MessageBoxInformation).pixmap(32, 32));
	ui->textBrowser->setHtml(text);

	const QRect available = screen()->availableGeometry();
	const int availableWidth = qMax(1, available.width() - 32);
	const int maximumHeight = qMax(1, available.height() - 48);
	const int dialogWidth = qMin(520, availableWidth);
	const int textWidth = qMax(160, dialogWidth - 96);

	QTextDocument measurement;
	measurement.setDefaultFont(ui->textBrowser->font());
	measurement.setHtml(text);
	measurement.setTextWidth(textWidth);
	const int documentHeight = qCeil(measurement.documentLayout()->documentSize().height());
	const int dialogHeight = qMin(maximumHeight, qMax(180, documentHeight + 68));

	setMaximumSize(availableWidth, maximumHeight);
	resize(dialogWidth, dialogHeight);
}

ScrollableMessageBox::~ScrollableMessageBox() = default;

void ScrollableMessageBox::information(QWidget * parent, const QString & title, const QString & text)
{
	QPointer<QWidget> safeParent(parent);
	MessageBoxCustom::showDialog(parent, [safeParent, title, text]()
	{
		if(!safeParent)
			return;

		ScrollableMessageBox dialog(safeParent, title, text);
		dialog.exec();
	});
}
