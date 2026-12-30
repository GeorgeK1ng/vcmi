package eu.vcmi.vcmi;

import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import org.libsdl.app.SDLActivity;

/** Converts TV remote input to local pointer events on the Android UI thread. */
final class TvRemoteCursorController extends TvInput
{
	private final View target;
	private float x;
	private float y;
	private boolean initialized;
	private int direction;
	private long moveStart;
	private long lastFrame;
	private boolean okDown;
	private int button;
	private final Runnable longPress = () -> {
		if (okDown && button == 0)
			press(MotionEvent.BUTTON_SECONDARY);
	};
	private final Runnable animate = this::advance;

	static TvRemoteCursorController forGame(final View surface)
	{
		return TvInput.isTelevision(surface.getContext()) ? new TvRemoteCursorController(surface) : null;
	}

	private TvRemoteCursorController(final View target)
	{
		super(target.getContext(), R.string.tv_game_controls);
		this.target = target;
		target.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> layout());
		layout();
	}

	private void layout()
	{
		if (shortSide() <= 0)
		{
			reset();
			return;
		}
		if (!initialized)
		{
			x = target.getWidth() / 2f;
			y = target.getHeight() / 2f;
			initialized = true;
		}
		clampPosition();
	}

	@Override
	boolean dispatchKeyEvent(final KeyEvent event)
	{
		return initialized && shortSide() > 0 && isRemote(event) && super.dispatchKeyEvent(event);
	}

	@Override
	void handleKey(int key, boolean down)
	{
		if (key == KeyEvent.KEYCODE_DPAD_CENTER)
			select(down);
		else if (key == KeyEvent.KEYCODE_PAGE_UP || key == KeyEvent.KEYCODE_PAGE_DOWN)
		{
			if (down)
				SDLActivity.onNativeMouse(0, MotionEvent.ACTION_SCROLL, 0, key == KeyEvent.KEYCODE_PAGE_UP ? 1 : -1, false);
		}
		else if (down && direction != key)
			startMoving(key);
		else if (!down && direction == key)
			stopMoving();
	}

	private static boolean isRemote(KeyEvent event)
	{
		if (event.getKeyCode() == KeyEvent.KEYCODE_BUTTON_B || event.isFromSource(InputDevice.SOURCE_JOYSTICK))
			return false;

		InputDevice device = event.getDevice();
		if (device == null)
			return true;

		// Some D-pad remotes also advertise joystick or gamepad support.
		boolean controller = device.supportsSource(InputDevice.SOURCE_GAMEPAD) || device.supportsSource(InputDevice.SOURCE_JOYSTICK);
		return !controller || !device.hasKeys(KeyEvent.KEYCODE_BUTTON_A)[0];
	}

	private void select(boolean down)
	{
		if (down && !okDown)
		{
			stopMoving();
			okDown = true;
			target.postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
		}
		else if (!down && okDown)
		{
			if (button == 0)
				press(MotionEvent.BUTTON_PRIMARY);
			release();
		}
	}

	private void startMoving(int key)
	{
		if (okDown && button == 0)
		{
			target.removeCallbacks(longPress);
			press(MotionEvent.BUTTON_PRIMARY);
		}
		stopMoving();
		direction = key;
		moveStart = lastFrame = SystemClock.uptimeMillis();
		move(shortSide() / 180f);
		target.postOnAnimation(animate);
	}

	private void advance()
	{
		if (direction == KeyEvent.KEYCODE_UNKNOWN)
			return;
		long now = SystemClock.uptimeMillis();
		long held = now - moveStart - 120;
		if (held > 0)
		{
			float speed = Math.min(1.3f, 0.18f + held / 650f);
			move(shortSide() * speed * Math.min(now - lastFrame, 50) / 1000f);
		}
		lastFrame = now;
		target.postOnAnimation(animate);
	}

	private void stopMoving()
	{
		direction = KeyEvent.KEYCODE_UNKNOWN;
		target.removeCallbacks(animate);
	}

	private int shortSide()
	{
		return Math.min(target.getWidth(), target.getHeight());
	}

	private void move(final float distance)
	{
		switch (direction)
		{
			case KeyEvent.KEYCODE_DPAD_LEFT -> x -= distance;
			case KeyEvent.KEYCODE_DPAD_RIGHT -> x += distance;
			case KeyEvent.KEYCODE_DPAD_UP -> y -= distance;
			case KeyEvent.KEYCODE_DPAD_DOWN -> y += distance;
		}
		clampPosition();
		SDLActivity.onNativeMouse(button, button == 0 ? MotionEvent.ACTION_HOVER_MOVE : MotionEvent.ACTION_MOVE, x, y, false);
	}

	private void clampPosition()
	{
		x = Math.max(0, Math.min(x, target.getWidth() - 1));
		y = Math.max(0, Math.min(y, target.getHeight() - 1));
	}

	private void press(final int mask)
	{
		button = mask;
		SDLActivity.onNativeMouse(button, MotionEvent.ACTION_DOWN, x, y, false);
	}

	private void release()
	{
		target.removeCallbacks(longPress);
		okDown = false;
		if (button != 0)
		{
			button = 0;
			SDLActivity.onNativeMouse(0, MotionEvent.ACTION_UP, x, y, false);
		}
	}

	@Override
	void reset()
	{
		super.reset();
		stopMoving();
		release();
	}
}
