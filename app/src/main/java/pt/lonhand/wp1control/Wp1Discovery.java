package pt.lonhand.wp1control;

import android.content.Context;
import android.net.wifi.WifiManager;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Wp1Discovery {
	private static final int DISCOVERY_PORT = 1901;
	private static final int DISCOVERY_TIMEOUT_MS = 4000;
	private static final byte[] DISCOVERY_REQUEST = {(byte) 0xFF, 0x01, 0x01, 0x02};
	private static final int RESPONSE_LENGTH = 36;

	private Wp1Discovery() {
	}

	static List<Device> discover(Context context) throws IOException {
		WifiManager wifiManager = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
		if (wifiManager == null) {
			throw new IOException("Não foi possível aceder ao Wi-Fi do telemóvel.");
		}

		WifiManager.MulticastLock multicastLock = wifiManager.createMulticastLock("wp1-discovery");
		multicastLock.setReferenceCounted(false);
		try {
			multicastLock.acquire();
		} catch (SecurityException exception) {
			throw new IOException("Sem permissão para procurar dispositivos na rede local.", exception);
		}

		try {
			return searchOnLocalNetwork();
		} finally {
			if (multicastLock.isHeld()) {
				multicastLock.release();
			}
		}
	}

	private static List<Device> searchOnLocalNetwork() throws IOException {
		Map<String, Device> devices = new LinkedHashMap<>();
		try (DatagramSocket socket = new DatagramSocket(null)) {
			socket.setReuseAddress(true);
			socket.setBroadcast(true);
			socket.bind(new InetSocketAddress(DISCOVERY_PORT));
			socket.setSoTimeout(DISCOVERY_TIMEOUT_MS);

			DatagramPacket request = new DatagramPacket(
					DISCOVERY_REQUEST,
					DISCOVERY_REQUEST.length,
					InetAddress.getByName("255.255.255.255"),
					DISCOVERY_PORT);
			socket.send(request);

			long deadline = System.currentTimeMillis() + DISCOVERY_TIMEOUT_MS;
			while (true) {
				int remaining = (int) (deadline - System.currentTimeMillis());
				if (remaining <= 0) {
					break;
				}

				byte[] buffer = new byte[512];
				DatagramPacket response = new DatagramPacket(buffer, buffer.length);
				socket.setSoTimeout(remaining);
				try {
					socket.receive(response);
				} catch (SocketTimeoutException exception) {
					break;
				}

				Device device = parseResponse(response);
				if (device != null) {
					String key = device.mac.isEmpty() ? device.ip : device.mac;
					if (!devices.containsKey(key)) {
						devices.put(key, device);
					}
				}
			}
		}
		return new ArrayList<>(devices.values());
	}

	static Device parseResponse(DatagramPacket packet) {
		byte[] data = packet.getData();
		int length = packet.getLength();
		for (int offset = 0; offset <= length - RESPONSE_LENGTH; offset++) {
			if ((data[offset] & 0xFF) != 0xFF
					|| (data[offset + 1] & 0xFF) != 0x24
					|| (data[offset + 2] & 0xFF) != 0x01) {
				continue;
			}

			int checksum = 0;
			for (int i = 0; i < RESPONSE_LENGTH; i++) {
				checksum = (checksum + (data[offset + i] & 0xFF)) & 0xFF;
			}
			if (checksum != 0) {
				continue;
			}

			String ip = packet.getAddress().getHostAddress();
			String mac = formatMac(data, offset + 9);
			String name = new String(data, offset + 19, 16, StandardCharsets.UTF_8)
					.replace('\0', ' ')
					.trim();
			if (name.isEmpty()) {
				name = "USR device";
			}
			return new Device(name, ip, mac);
		}
		return null;
	}

	private static String formatMac(byte[] data, int offset) {
		StringBuilder mac = new StringBuilder(17);
		for (int i = 0; i < 6; i++) {
			if (i > 0) {
				mac.append('-');
			}
			mac.append(String.format("%02X", data[offset + i] & 0xFF));
		}
		return mac.toString();
	}

	static final class Device {
		final String name;
		final String ip;
		final String mac;

		Device(String name, String ip, String mac) {
			this.name = name;
			this.ip = ip;
			this.mac = mac;
		}

	}
}
