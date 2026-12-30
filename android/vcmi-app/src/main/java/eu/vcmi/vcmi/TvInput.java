package eu.vcmi.vcmi;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.hardware.input.InputManager;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.Toast;

abstract class TvInput implements InputManager.InputDeviceListener
{
	private final Context context;
	private final InputManager manager;
	private int directionDevice = -1;
	private int buttonDevice = -1;
	private int direction;
	private boolean joystickActive;
	private int hint;

	TvInput(Context context, int hint)
	{
		this.context = context;
		manager = (InputManager) context.getSystemService(Context.INPUT_SERVICE);
		this.hint = hint;
	}

	void setActive(boolean active)
	{
		if (active)
			manager.registerInputDeviceListener(this, null);
		else
		{
			manager.unregisterInputDeviceListener(this);
			reset();
		}
	}

	@Override
	public void onInputDeviceRemoved(int id)
	{
		if (directionDevice == id || buttonDevice == id)
			reset();
	}

	@Override public void onInputDeviceAdded(int id) {}
	@Override public void onInputDeviceChanged(int id) {}

	static boolean isTelevision(final Context context)
	{
		if (context == null)
			return false;

		final int mode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK;
		if (mode == Configuration.UI_MODE_TYPE_TELEVISION || context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK))
			return true;

		if (context instanceof Activity activity)
		{
			final Intent intent = activity.getIntent();
			return intent != null && intent.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
		}
		return false;
	}

	void reset()
	{
		directionDevice = -1;
		buttonDevice = -1;
		direction = KeyEvent.KEYCODE_UNKNOWN;
		joystickActive = false;
	}

	abstract void handleKey(int key, boolean down);

	boolean dispatchKeyEvent(KeyEvent event)
	{
		if (!isPointerDevice(event) || (event.getAction() != KeyEvent.ACTION_DOWN && event.getAction() != KeyEvent.ACTION_UP))
			return false;

		int key = switch (event.getKeyCode())
		{
			case KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> KeyEvent.KEYCODE_DPAD_CENTER;
			case KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BACK;
			case KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
				KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_PAGE_DOWN -> event.getKeyCode();
			default -> KeyEvent.KEYCODE_UNKNOWN;
		};
		if (key == KeyEvent.KEYCODE_UNKNOWN)
			return false;
		if (event.isCanceled())
		{
			reset();
			return true;
		}

		boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
		if (down && event.getRepeatCount() > 0 && key != KeyEvent.KEYCODE_PAGE_UP && key != KeyEvent.KEYCODE_PAGE_DOWN)
			return true;

		if (key == KeyEvent.KEYCODE_DPAD_CENTER)
		{
			if (down ? buttonDevice != -1 : buttonDevice != event.getDeviceId())
				return true;
			buttonDevice = down ? event.getDeviceId() : -1;
		}
		if (key >= KeyEvent.KEYCODE_DPAD_UP && key <= KeyEvent.KEYCODE_DPAD_RIGHT)
		{
			if (!down && (joystickActive || directionDevice != event.getDeviceId() || direction != key))
				return true;
			joystickActive = false;
			directionDevice = down ? event.getDeviceId() : -1;
			direction = down ? key : KeyEvent.KEYCODE_UNKNOWN;
		}
		if (down && hint != 0 && key == direction)
		{
			Toast.makeText(context, hint, Toast.LENGTH_LONG).show();
			hint = 0;
		}
		handleKey(key, down);
		return true;
	}

	boolean dispatchGenericMotionEvent(MotionEvent event)
	{
		if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.getAction() != MotionEvent.ACTION_MOVE)
			return false;

		int next = joystickDirection(event);
		if (next == KeyEvent.KEYCODE_UNKNOWN && (!joystickActive || directionDevice != event.getDeviceId()))
			return true;
		joystickActive = next != KeyEvent.KEYCODE_UNKNOWN;
		directionDevice = joystickActive ? event.getDeviceId() : -1;
		if (next != direction)
		{
			if (direction != KeyEvent.KEYCODE_UNKNOWN)
				handleKey(direction, false);
			direction = next;
			if (direction != KeyEvent.KEYCODE_UNKNOWN)
				handleKey(direction, true);
		}
		return true;
	}

	private static int joystickDirection(MotionEvent event)
	{
		final float threshold = 0.5f;
		float x = event.getAxisValue(MotionEvent.AXIS_HAT_X);
		float y = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
		if (Math.max(Math.abs(x), Math.abs(y)) < threshold)
		{
			x = event.getAxisValue(MotionEvent.AXIS_X);
			y = event.getAxisValue(MotionEvent.AXIS_Y);
		}
		if (Math.max(Math.abs(x), Math.abs(y)) < threshold)
			return KeyEvent.KEYCODE_UNKNOWN;

		if (Math.abs(x) > Math.abs(y))
			return x < 0 ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT;
		return y < 0 ? KeyEvent.KEYCODE_DPAD_UP : KeyEvent.KEYCODE_DPAD_DOWN;
	}

	private static boolean isPointerDevice(KeyEvent event)
	{
		if (event.isFromSource(InputDevice.SOURCE_GAMEPAD))
			return true;

		InputDevice device = event.getDevice();
		if (device != null && device.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC)
			return false;

		if (event.isFromSource(InputDevice.SOURCE_DPAD))
			return true;

		if (device == null || device.isVirtual())
			return false;

		return event.isFromSource(InputDevice.SOURCE_KEYBOARD) || device.supportsSource(InputDevice.SOURCE_DPAD);
	}
}
