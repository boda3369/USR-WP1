package pt.lonhand.wp1control;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

final class Wp1Client {
	private static final byte[] GET_STATE = {(byte) 0x55, (byte) 0xAA, 0x00, 0x03, 0x00, 0x0A, 0x00, 0x0D};
	private static final byte[] TURN_ON = {(byte) 0x55, (byte) 0xAA, 0x00, 0x03, 0x00, 0x02, 0x01, 0x06};
	private static final byte[] TURN_OFF = {(byte) 0x55, (byte) 0xAA, 0x00, 0x03, 0x00, 0x01, 0x01, 0x05};

	private final String host;
	private final int port;
	private final String password;

	Wp1Client(String host, int port, String password) {
		this.host = host;
		this.port = port;
		this.password = password;
	}

	boolean getState() throws IOException {
		byte[] response = transact(GET_STATE);
		validateResponse(response, 0x8A, 8);
		int state = response[6] & 0xFF;
		if (state != 0 && state != 1) {
			throw new IOException("O dispositivo devolveu um estado inválido.");
		}
		return state == 1;
	}

	boolean setState(boolean on) throws IOException {
		byte[] response = transact(on ? TURN_ON : TURN_OFF);
		validateResponse(response, on ? 0x82 : 0x81, 9);
		int channel = response[6] & 0xFF;
		int state = response[7] & 0xFF;
		if (channel != 1 || state != (on ? 1 : 0)) {
			throw new IOException("A confirmação do dispositivo não corresponde ao comando.");
		}
		return state == 1;
	}

	private byte[] transact(byte[] command) throws IOException {
		try (Socket socket = new Socket()) {
			socket.connect(new InetSocketAddress(host, port), 5000);
			socket.setSoTimeout(5000);
			DataInputStream input = new DataInputStream(socket.getInputStream());
			OutputStream output = socket.getOutputStream();

			output.write((password + "\r\n").getBytes(StandardCharsets.UTF_8));
			output.flush();
			byte[] authentication = new byte[2];
			input.readFully(authentication);
			if (authentication[0] != 'O' || authentication[1] != 'K') {
				throw new IOException("Local WP1 password rejected. Use the configured device password; if unchanged, try admin. It is not the Wi-Fi or LonHand account password.");
			}

			output.write(command);
			output.flush();
			return readFrame(input);
		}
	}

	private static byte[] readFrame(DataInputStream input) throws IOException {
		byte[] prefix = new byte[4];
		input.readFully(prefix);
		if ((prefix[0] & 0xFF) != 0xAA || (prefix[1] & 0xFF) != 0x55) {
			throw new IOException("Resposta do dispositivo com cabeçalho inválido.");
		}

		int payloadLength = ((prefix[2] & 0xFF) << 8) | (prefix[3] & 0xFF);
		if (payloadLength < 1 || payloadLength > 32) {
			throw new IOException("Resposta do dispositivo com comprimento inválido.");
		}

		byte[] frame = new byte[4 + payloadLength + 1];
		System.arraycopy(prefix, 0, frame, 0, prefix.length);
		input.readFully(frame, prefix.length, frame.length - prefix.length);
		return frame;
	}

	private static void validateResponse(byte[] response, int command, int expectedLength) throws IOException {
		if (response.length != expectedLength
				|| response[2] != 0
				|| (response[3] & 0xFF) != expectedLength - 5
				|| response[4] != 0
				|| (response[5] & 0xFF) != command) {
			throw new IOException("Resposta inesperada do dispositivo.");
		}

		int checksum = 0;
		for (int i = 2; i < response.length - 1; i++) {
			checksum = (checksum + (response[i] & 0xFF)) & 0xFF;
		}
		if (checksum != (response[response.length - 1] & 0xFF)) {
			throw new IOException("A resposta do dispositivo falhou na validação.");
		}
	}
}
