package me.velc.devqs;

import static android.Manifest.permission.WRITE_SECURE_SETTINGS;
import static me.velc.devqs.utils.Logger.log;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.net.Uri;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.view.LayoutInflater;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.CallSuper;
import androidx.annotation.NonNull;

import java.util.Locale;
import java.util.Objects;

import me.velc.devqs.shell.Shell;
import me.velc.devqs.utils.Network;

public abstract class BaseDevQsTileService extends TileService {

	private final String settingName;
	protected final Shell shell;

	protected BaseDevQsTileService(String settingName) {
		this.settingName = settingName;
		this.shell = Shell.getInstance();
	}

	protected final boolean canWriteSetting() {
		int result = checkSelfPermission(WRITE_SECURE_SETTINGS);
		return result == PackageManager.PERMISSION_GRANTED;
	}

	protected final boolean isSettingEnabled() {
		return "1".equals(Settings.Global.getString(getContentResolver(), settingName));
	}

	private final ContentObserver observer = new ContentObserver(null) {
		@Override
		public void onChange(boolean selfChange, Uri uri) {
			var tile = getQsTile();
			int state = isLocked() // @formatter:off
					? Tile.STATE_UNAVAILABLE
					: isSettingEnabled()
							? Tile.STATE_ACTIVE
							: Tile.STATE_INACTIVE; // @formatter:on
			onUpdateTile(tile, tile.getLabel(), state);
		}
	};

	@CallSuper
	@Override
	public void onStartListening() {
		var uri = Settings.Global.getUriFor(settingName);
		observer.onChange(true, uri);

		getContentResolver().registerContentObserver(uri, false, observer);

		if (shell.isPermissionGranted() && !canWriteSetting()) {
			shell.execute("pm", "grant", getPackageName(), WRITE_SECURE_SETTINGS);
		}
	}

	@SuppressLint("StartActivityAndCollapseDeprecated")
	@Override
	public void onClick() {
		if (canWriteSetting()) {
			var tile = getQsTile();
			if (tile.getState() == Tile.STATE_ACTIVE) {
				Settings.Global.putString(getContentResolver(), settingName, "0");
				onUpdateTile(tile, tile.getLabel(), Tile.STATE_INACTIVE);
			} else if (canEnableSetting()) {
				Settings.Global.putString(getContentResolver(), settingName, "1");
				onUpdateTile(tile, tile.getLabel(), Tile.STATE_ACTIVE);
			} else {
				showCannotEnableSettingReason();
			}
		} else if (shell.shouldRequestPermission()) {
			shell.requestPermission(this);
		} else {
			showPermissionRequestDialog();
		}
	}

	@CallSuper
	protected void onUpdateTile(@NonNull Tile tile, @NonNull CharSequence label, int state) {
		if (!tile.getLabel().equals(label) || tile.getState() != state) {
			tile.setLabel(label);
			tile.setState(state);
			tile.updateTile();
		}
	}

	protected boolean canEnableSetting() {
		return true;
	}

	protected void showCannotEnableSettingReason() {}

	private void showPermissionRequestDialog() {
		var command = String.format(
				Locale.ROOT,
				"adb shell pm grant %s %s",
				getPackageName(),
				WRITE_SECURE_SETTINGS);

		var view = LayoutInflater.from(this).inflate(R.layout.permission_request_body, null);
		view.<TextView>findViewById(R.id.command).setText(command);

		var dialog = new AlertDialog.Builder(this)
				.setTitle(R.string.app_name)
				.setView(view)
				.setPositiveButton(android.R.string.ok, null)
				.setNeutralButton(android.R.string.copy,
				                  (di, which) -> copyCommandToClipboard(command));
		showDialog(dialog.create());
	}

	private void copyCommandToClipboard(String command) {
		var manager = getSystemService(ClipboardManager.class);
		var data = ClipData.newPlainText(null, command);
		manager.setPrimaryClip(data);

		Toast.makeText(this, R.string.msg_copied, Toast.LENGTH_SHORT).show();
	}

	@CallSuper
	@Override
	public void onStopListening() {
		getContentResolver().unregisterContentObserver(observer);
	}

	public static class DeveloperOptions extends BaseDevQsTileService {

		private static final String ALLOWED_ACTIVITY;
		private static final String BLOCKED_ACTIVITY;

		static {
			var format = "com.android.settings/.Settings$DevelopmentSettings%sActivity";
			ALLOWED_ACTIVITY = String.format(Locale.ROOT, format, "Dashboard");
			BLOCKED_ACTIVITY = String.format(Locale.ROOT, format, "Disabled");
		}

		public DeveloperOptions() {
			super(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED);
		}

		@Override
		protected void onUpdateTile(@NonNull Tile tile, @NonNull CharSequence label, int state) {
			if (tile.getState() != state && shell.isPermissionGranted()) {
				if (state == Tile.STATE_ACTIVE) {
					shell.execute("pm", "disable", BLOCKED_ACTIVITY);
					shell.execute("pm", "enable", ALLOWED_ACTIVITY);
				} else if (state == Tile.STATE_INACTIVE) {
					shell.execute("pm", "disable", ALLOWED_ACTIVITY);
					shell.execute("pm", "enable", BLOCKED_ACTIVITY);
				}
			}
			super.onUpdateTile(tile, label, state);
		}
	}

	public static class UsbDebugging extends BaseDevQsTileService {

		public UsbDebugging() {
			super(Settings.Global.ADB_ENABLED);
		}
	}

	public static class WirelessDebugging extends BaseDevQsTileService
			implements NsdManager.DiscoveryListener {

		public WirelessDebugging() {
			super("adb_wifi_enabled");
		}

		@Override
		public void onStartListening() {
			super.onStartListening();
			if (shell.isPermissionGranted()) return;
//			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) return;

			var nsdm = getSystemService(NsdManager.class);
			if (nsdm == null) return;
			nsdm.discoverServices("_adb-tls-connect._tcp", NsdManager.PROTOCOL_DNS_SD, this);
		}

		@Override
		public void onDiscoveryStarted(String serviceType) {
			log("onDiscoveryStarted(%s)", serviceType);
		}

		@Override
		public void onStartDiscoveryFailed(String serviceType, int errorCode) {
			log("onStartDiscoveryFailed(%s, %d)", serviceType, errorCode);
		}

		@Override
		public void onServiceFound(NsdServiceInfo serviceInfo) {
			if (!isSettingEnabled()) return;
			log("onServiceFound(%s)", serviceInfo);

			var nsdm = getSystemService(NsdManager.class);
			//noinspection deprecation
			nsdm.resolveService(serviceInfo, new NsdManager.ResolveListener() {
				@Override
				public void onServiceResolved(NsdServiceInfo serviceInfo) {
					WirelessDebugging.this.onServiceResolved(serviceInfo);
				}

				@Override
				public void onResolveFailed(NsdServiceInfo serviceInfo, int errorCode) {
					WirelessDebugging.this.onResolveFailed(serviceInfo, errorCode);
				}
			});
		}

		void onServiceResolved(NsdServiceInfo serviceInfo) {
			if (!isSettingEnabled()) return;
			log("onServiceResolved(%s)", serviceInfo);

			//noinspection deprecation
			var serviceAddr = serviceInfo.getHost().getHostAddress();
			log("Service Address: %s", serviceAddr);
			int servicePort = serviceInfo.getPort();
			log("Service Port: %d", servicePort);

			var ipv4Addr = Network.getIpv4Address(this);
			log("IPv4 Address: %s", ipv4Addr);

			if (Objects.equals(serviceAddr, ipv4Addr)) {
				var label = String.format(Locale.ROOT, "%s : %d", serviceAddr, servicePort);
				int state = isLocked() ? Tile.STATE_UNAVAILABLE : Tile.STATE_ACTIVE;
				onUpdateTile(getQsTile(), label, state);
			}
		}

		void onResolveFailed(NsdServiceInfo serviceInfo, int errorCode) {
			log("onResolveFailed(%s, %d)", serviceInfo, errorCode);
		}

		@Override
		public void onServiceLost(NsdServiceInfo serviceInfo) {
			log("onServiceLost(%s)", serviceInfo);
		}

		@Override
		protected void onUpdateTile(@NonNull Tile tile, @NonNull CharSequence label, int state) {
			var newLabel = !isSettingEnabled()
					? getText(R.string.label_wireless_debugging)
					: shell.isPermissionGranted()
							? getLabelFromShell()
							: label;
			super.onUpdateTile(tile, newLabel, state);
		}

		private String getLabelFromShell() {
			var addr = Network.getIpv4Address(this);
			var port = shell.execute("sh", "-c", "usleep 10000 && getprop service.adb.tls.port");
			return String.format(Locale.ROOT, "%s : %s", addr, port);
		}

		@Override
		protected boolean canEnableSetting() {
			return Network.isWifiConnected(this);
		}

		@Override
		protected void showCannotEnableSettingReason() {
			var dialog = new AlertDialog.Builder(this)
					.setTitle(R.string.app_name)
					.setMessage(R.string.msg_network_connect)
					.setPositiveButton(android.R.string.ok, null);
			showDialog(dialog.create());
		}

		@Override
		public void onStopListening() {
			super.onStopListening();
//			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) return;
			try {
				var nsdm = getSystemService(NsdManager.class);
				if (nsdm == null) return;
				nsdm.stopServiceDiscovery(this);
			} catch (IllegalArgumentException ignored) {
			}
		}

		@Override
		public void onDiscoveryStopped(String serviceType) {
			log("onDiscoveryStopped(%s)", serviceType);
		}

		@Override
		public void onStopDiscoveryFailed(String serviceType, int errorCode) {
			log("onStopDiscoveryFailed(%s, %d)", serviceType, errorCode);
		}
	}
}