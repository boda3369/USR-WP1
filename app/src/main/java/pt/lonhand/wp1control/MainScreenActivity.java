package pt.lonhand.wp1control;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainScreenActivity extends Activity {
	private static final String DEVICE_PASSWORD = "admin";
	private static final int DEVICE_PORT = 8899;
	private static final int BACKGROUND = Color.rgb(9, 24, 40);
	private static final int OFF_COLOR = Color.rgb(41, 65, 87);
	private static final int ON_COLOR = Color.rgb(23, 170, 125);
	private static final int DISABLED_COLOR = Color.rgb(45, 54, 64);

	private final ExecutorService executor = Executors.newSingleThreadExecutor();
	private Button toggleButton;
	private TextView statusView;
	private ProgressBar progressBar;
	private SwipeRefreshLayout refreshLayout;
	private String deviceIp;
	private boolean relayOn;
	private boolean stateKnown;
	private boolean busy;

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		getWindow().setStatusBarColor(BACKGROUND);
		getWindow().setNavigationBarColor(BACKGROUND);

		LinearLayout content = new LinearLayout(this);
		content.setOrientation(LinearLayout.VERTICAL);
		content.setGravity(Gravity.CENTER_HORIZONTAL);
		content.setBackgroundColor(BACKGROUND);
		int padding = dp(24);
		content.setPadding(padding, dp(36), padding, padding);
		refreshLayout = new SwipeRefreshLayout(this);
		refreshLayout.setColorSchemeColors(ON_COLOR);
		refreshLayout.addView(content, new SwipeRefreshLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		refreshLayout.setOnRefreshListener(() -> {
			if (busy) {
				refreshLayout.setRefreshing(false);
				return;
			}
			if (deviceIp == null) {
				discoverDevices();
			} else {
				readState();
			}
		});
		setContentView(refreshLayout);

		TextView title = new TextView(this);
		title.setText("USR-WP1");
		title.setTextColor(Color.WHITE);
		title.setTextSize(30);
		title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
		title.setGravity(Gravity.CENTER);
		content.addView(title, matchWrap());

		TextView subtitle = new TextView(this);
		subtitle.setText("SMART SOCKET");
		subtitle.setTextColor(Color.rgb(130, 164, 186));
		subtitle.setTextSize(13);
		subtitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
		subtitle.setGravity(Gravity.CENTER);
		addSpaced(content, subtitle, 6);

		statusView = new TextView(this);
		statusView.setTextColor(Color.rgb(205, 218, 228));
		statusView.setTextSize(16);
		statusView.setGravity(Gravity.CENTER);
		statusView.setText("Searching for your outlet…");
		statusView.setOnClickListener(view -> {
			if (!busy && stateKnown) {
				showConnectionDetails();
			}
		});
		addSpaced(content, statusView, 34);

		progressBar = new ProgressBar(this);
		progressBar.setVisibility(View.GONE);
		addSpaced(content, progressBar, 14);

		toggleButton = new Button(this);
		toggleButton.setTextColor(Color.WHITE);
		toggleButton.setTextSize(32);
		toggleButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
		toggleButton.setAllCaps(false);
		toggleButton.setElevation(dp(8));
		toggleButton.setBackground(circle(DISABLED_COLOR));
		toggleButton.setEnabled(false);
		toggleButton.setContentDescription("Outlet status and power control");
		toggleButton.setOnClickListener(view -> onTogglePressed());
		LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(dp(220), dp(220));
		buttonParams.topMargin = dp(24);
		content.addView(toggleButton, buttonParams);

		TextView hint = new TextView(this);
		hint.setText("Tap to switch · Pull down to refresh");
		hint.setTextColor(Color.rgb(130, 164, 186));
		hint.setTextSize(14);
		hint.setGravity(Gravity.CENTER);
		addSpaced(content, hint, 22);

		discoverDevices();
	}

	private void onTogglePressed() {
		if (busy) {
			return;
		}
		if (deviceIp == null) {
			discoverDevices();
			return;
		}
		if (!stateKnown) {
			readState();
			return;
		}
		if (relayOn) {
			setRelay(false);
		} else {
			confirmTurnOn();
		}
	}

	private void discoverDevices() {
		deviceIp = null;
		stateKnown = false;
		setBusy(true, "Searching for your outlet…");
		executor.execute(() -> {
			try {
				List<Wp1Discovery.Device> devices = Wp1Discovery.discover(this);
				runOnUiThread(() -> handleDiscoveredDevices(devices));
			} catch (IOException exception) {
				runOnUiThread(() -> showError(exception));
			}
		});
	}

	private void handleDiscoveredDevices(List<Wp1Discovery.Device> devices) {
		if (devices.isEmpty()) {
			setBusy(false, "Outlet not found. Tap to search again.");
			return;
		}
		if (devices.size() == 1) {
			selectDevice(devices.get(0));
			return;
		}

		String[] names = new String[devices.size()];
		for (int i = 0; i < devices.size(); i++) {
			Wp1Discovery.Device device = devices.get(i);
			String suffix = device.mac.length() >= 5 ? " · " + device.mac.substring(device.mac.length() - 5) : "";
			names[i] = device.name + suffix;
		}
		setBusy(false, "Choose your outlet.");
		new AlertDialog.Builder(this)
				.setTitle("Devices found")
				.setItems(names, (dialog, which) -> selectDevice(devices.get(which)))
				.setNegativeButton("Cancel", null)
				.show();
	}

	private void selectDevice(Wp1Discovery.Device device) {
		deviceIp = device.ip;
		readState();
	}

	private void readState() {
		if (deviceIp == null) {
			discoverDevices();
			return;
		}
		setBusy(true, "Checking outlet…");
		executor.execute(() -> {
			try {
				boolean currentState = createClient().getState();
				runOnUiThread(() -> showState(currentState));
			} catch (IOException exception) {
				runOnUiThread(() -> showError(exception));
			}
		});
	}

	private void setRelay(boolean turnOn) {
		setBusy(true, turnOn ? "Turning on…" : "Turning off…");
		executor.execute(() -> {
			try {
				boolean currentState = createClient().setState(turnOn);
				runOnUiThread(() -> showState(currentState));
			} catch (IOException exception) {
				runOnUiThread(() -> showError(exception));
			}
		});
	}

	private Wp1Client createClient() {
		return new Wp1Client(deviceIp, DEVICE_PORT, DEVICE_PASSWORD);
	}

	private void showState(boolean currentState) {
		relayOn = currentState;
		stateKnown = true;
		setBusy(false, "Connected");
	}

	private void showError(IOException exception) {
		stateKnown = false;
		String detail = exception.getMessage();
		if (detail != null && detail.startsWith("Local WP1 password rejected")) {
			setBusy(false, "Authentication failed. Check the WP1's local password.");
		} else {
			setBusy(false, "Can't reach the outlet. Tap to retry.");
		}
	}

	private void showConnectionDetails() {
		String details = "IP address: " + deviceIp
				+ "\nPort: " + DEVICE_PORT
				+ "\nLocal password: " + DEVICE_PASSWORD;
		new AlertDialog.Builder(this)
				.setTitle("Connection details")
				.setMessage(details)
				.setPositiveButton("OK", null)
				.show();
	}

	private void confirmTurnOn() {
		new AlertDialog.Builder(this)
				.setTitle("Turn on the outlet?")
				.setMessage("Make sure the heater and socket are safe to operate.")
				.setNegativeButton("Cancel", null)
				.setPositiveButton("Turn on", (dialog, which) -> setRelay(true))
				.show();
	}

	private void setBusy(boolean isBusy, String status) {
		busy = isBusy;
		if (!isBusy && refreshLayout != null && refreshLayout.isRefreshing()) {
			refreshLayout.setRefreshing(false);
		}
		statusView.setText(status);
		progressBar.setVisibility(isBusy ? View.VISIBLE : View.GONE);
		toggleButton.setEnabled(!isBusy);
		if (isBusy) {
			toggleButton.setText("…");
			toggleButton.setBackground(circle(DISABLED_COLOR));
			toggleButton.setContentDescription(status);
		} else if (!stateKnown) {
			toggleButton.setText("RETRY");
			toggleButton.setTextSize(20);
			toggleButton.setBackground(circle(OFF_COLOR));
			toggleButton.setContentDescription("Retry connection");
		} else {
			toggleButton.setText(relayOn ? "ON" : "OFF");
			toggleButton.setTextSize(32);
			toggleButton.setBackground(circle(relayOn ? ON_COLOR : OFF_COLOR));
			toggleButton.setContentDescription(relayOn ? "Outlet is on. Tap to turn it off." : "Outlet is off. Tap to turn it on.");
		}
	}

	private GradientDrawable circle(int color) {
		GradientDrawable background = new GradientDrawable();
		background.setShape(GradientDrawable.OVAL);
		background.setColor(color);
		background.setStroke(dp(2), Color.argb(80, 255, 255, 255));
		return background;
	}

	private void addSpaced(LinearLayout parent, View view, int topMarginDp) {
		LinearLayout.LayoutParams params = matchWrap();
		params.topMargin = dp(topMarginDp);
		parent.addView(view, params);
	}

	private LinearLayout.LayoutParams matchWrap() {
		return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
	}

	private int dp(int value) {
		return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
	}

	@Override
	protected void onDestroy() {
		executor.shutdownNow();
		super.onDestroy();
	}
}
