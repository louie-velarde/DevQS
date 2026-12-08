package me.velc.devqs.shell;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.service.quicksettings.TileService;
import android.text.TextUtils;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.channels.NotYetBoundException;

import me.velc.devqs.utils.Logger;
import rikka.shizuku.Shizuku;

public class Shell {

	public static Shell getInstance() {
		return InstanceHolder.INSTANCE;
	}

	/* private */ boolean bound;

	/* private */ Shell() {
		bound = false;
		Shizuku.addBinderReceivedListenerSticky(() -> bound = true);
		Shizuku.addBinderDeadListener(() -> bound = false);
	}

	public boolean isPermissionGranted() {
		return bound
		       && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
	}

	public boolean shouldRequestPermission() {
		return bound
		       && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_DENIED
		       && !Shizuku.shouldShowRequestPermissionRationale();
	}

	/* package */ void requestPermission() {
		if (!bound) {
			throw new NotYetBoundException();
		}
		Shizuku.requestPermission(748);
	}

	@SuppressLint("StartActivityAndCollapseDeprecated")
	public void requestPermission(@NonNull TileService service) {
		if (!bound) {
			throw new NotYetBoundException();
		}

		var intent = new Intent(service, PermissionActivity.class);
		intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK);
		intent.addFlags(Intent.FLAG_ACTIVITY_TASK_ON_HOME);

		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
			service.startActivityAndCollapse(PendingIntent.getActivity(
					service,
					View.generateViewId(),
					intent,
					PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT));
		} else {
			//noinspection deprecation
			service.startActivityAndCollapse(intent);
		}
	}

	@Nullable
	public String execute(@NonNull String... commands) {
		if (!isPermissionGranted()) {
			throw new SecurityException("Permission is not granted");
		}
		try {
			//noinspection deprecation
			var process = Shizuku.newProcess(commands, null, null);
			try (var is = process.getInputStream();
			     var isr = new InputStreamReader(is);
			     var br = new BufferedReader(isr)) {
				var output = new StringBuilder();
				for (String line; (line = br.readLine()) != null; ) {
					if (output.length() > 0) {
						output.append(System.lineSeparator());
					}
					output.append(line);
				}
				return output.toString();
			} finally {
				process.waitFor();
			}
		} catch (RuntimeException | IOException | InterruptedException e) {
			Logger.log(e, "An error occurred while executing [%s]", TextUtils.join(" ", commands));
			return null;
		}
	}

	private static class InstanceHolder {

		/* private */ static final Shell INSTANCE = new Shell();
	}
}