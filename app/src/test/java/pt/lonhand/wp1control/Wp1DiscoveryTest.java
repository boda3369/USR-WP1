package pt.lonhand.wp1control;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertNotNull;

import org.junit.Test;

import java.net.DatagramPacket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;

public final class Wp1DiscoveryTest {
	@Test
	public void parsesValidDiscoveryResponse() throws Exception {
		byte[] response = createResponse("WP1 Heater", new byte[]{0x12, 0x34, 0x56, 0x78, (byte) 0x9A, (byte) 0xBC});
		DatagramPacket packet = new DatagramPacket(response, response.length, InetAddress.getByName("192.168.1.42"), 1901);

		Wp1Discovery.Device device = Wp1Discovery.parseResponse(packet);

		assertNotNull(device);
		assertEquals("192.168.1.42", device.ip);
		assertEquals("WP1 Heater", device.name);
		assertEquals("12-34-56-78-9A-BC", device.mac);
	}

	@Test
	public void rejectsBadChecksumAndUnknownPacket() throws Exception {
		byte[] invalidChecksum = createResponse("WP1", new byte[]{1, 2, 3, 4, 5, 6});
		invalidChecksum[35]++;
		DatagramPacket checksumPacket = new DatagramPacket(invalidChecksum, invalidChecksum.length, InetAddress.getByName("192.168.1.42"), 1901);
		assertNull(Wp1Discovery.parseResponse(checksumPacket));

		byte[] unknown = new byte[36];
		DatagramPacket unknownPacket = new DatagramPacket(unknown, unknown.length, InetAddress.getByName("192.168.1.42"), 1901);
		assertNull(Wp1Discovery.parseResponse(unknownPacket));
	}

	private static byte[] createResponse(String name, byte[] mac) {
		byte[] response = new byte[36];
		response[0] = (byte) 0xFF;
		response[1] = 0x24;
		response[2] = 0x01;
		response[3] = 0x01;
		System.arraycopy(mac, 0, response, 9, 6);
		byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
		System.arraycopy(nameBytes, 0, response, 19, Math.min(nameBytes.length, 16));

		int checksum = 0;
		for (int i = 0; i < response.length - 1; i++) {
			checksum = (checksum - response[i]) & 0xFF;
		}
		response[35] = (byte) checksum;
		return response;
	}
}
