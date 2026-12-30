package eu.vcmi.vcmi;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;

import eu.vcmi.vcmi.util.Log;

public class TvActivityLauncher extends Activity
{
	@Override
	protected void onCreate(Bundle savedInstanceState)
	{
		super.onCreate(savedInstanceState);

		try
		{
			if (!resumeVcmiTask())
			{
				Intent launcher = new Intent(this, ActivityLauncher.class);
				launcher.setAction(Intent.ACTION_MAIN);
				launcher.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
				launcher.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
				startActivity(launcher);
			}
		}
		finally
		{
			finish();
		}
	}

	private boolean resumeVcmiTask()
	{
		ActivityManager manager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
		ComponentName launcher = new ComponentName(this, ActivityLauncher.class);
		for (ActivityManager.AppTask task : manager.getAppTasks())
		{
			try
			{
				// Both the launcher and the game share a task rooted at ActivityLauncher.
				ActivityManager.RecentTaskInfo info = task.getTaskInfo();
				if (info != null && info.baseIntent != null && launcher.equals(info.baseIntent.getComponent()))
				{
					task.moveToFront();
					return true;
				}
			}
			catch (IllegalArgumentException e)
			{
				// The task can disappear between getAppTasks() and moveToFront().
				Log.w(this, "Task no longer available: " + e);
			}
		}
		return false;
	}
}
