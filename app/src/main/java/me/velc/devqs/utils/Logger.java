package me.velc.devqs.utils;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

public final class Logger {

	private static final String TAG = "DevQS";

	public static void log(
			@NonNull String format, @NonNull Object... args) {
//		 Log.d(TAG, String.format(Locale.ROOT, format, args));
	}

	public static void log(
			@Nullable Throwable t, @NonNull String format, @NonNull Object... args) {
		Log.e(TAG, String.format(Locale.ROOT, format, args), t);
	}

	private Logger() {}
}