package eu.vcmi.vcmi;

import android.app.Activity;
import android.content.res.Resources;
import android.view.KeyEvent;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import eu.vcmi.vcmi.util.FileUtil;

/** Qt drops the Android input source when translating key events. */
final class TvQtInput extends TvInput
{
	TvQtInput(Activity activity)
	{
		super(activity, R.string.tv_pointer_controls);
		if (activity.hasWindowFocus())
			setActive(true);
	}

	@SuppressWarnings(Const.JNI_METHOD_SUPPRESS)
	static byte[] getTvPointerArrow()
	{
		// PointerIcon has no public bitmap accessor. Some Android builds omit this drawable.
		Resources resources = Resources.getSystem();
		int id = resources.getIdentifier("pointer_arrow", "drawable", "android");
		if (id == 0)
			return null;

		try (InputStream stream = resources.openRawResource(id))
		{
			ByteArrayOutputStream data = new ByteArrayOutputStream();
			FileUtil.copyStream(stream, data);
			return data.toByteArray();
		}
		catch (Resources.NotFoundException | IOException e)
		{
			return null;
		}
	}

	@Override
	native void handleKey(int key, boolean down);

	@Override
	void reset()
	{
		super.reset();
		handleKey(KeyEvent.KEYCODE_UNKNOWN, false);
	}
}
