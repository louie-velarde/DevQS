package me.velc.devqs.shell;

import android.app.Activity;
import android.os.Bundle;

public class PermissionActivity extends Activity {

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		finish();

		var shell = Shell.getInstance();
		if (shell.shouldRequestPermission()) {
			shell.requestPermission();
		}
	}
}