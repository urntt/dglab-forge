package com.urntt.dglab.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.zxing.ChecksumException;
import com.google.zxing.FormatException;
import com.google.zxing.qrcode.decoder.Decoder;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PairingQrTest {
	@Test
	void pairingText() {
		String url = PairingUrl.of("192.168.100.200", 65535, "terminal");
		assertEquals("https://www.dungeon-lab.com/app-download.php#DGLAB-SOCKET#ws://192.168.100.200:65535/terminal", url);
		String ipv6 = PairingUrl.of("fe80::1", 9999, "id");
		assertEquals("ws://[fe80::1]:9999/id", ipv6.substring(ipv6.lastIndexOf('#') + 1), "pairing address for an IPv6 host");
	}

	/** The code must hold exactly the pairing text, even the longest one, as a phone's camera reads it. */
	@Test
	void codeDecodesToThePairingText() throws FormatException, ChecksumException {
		String url = PairingUrl.of("192.168.100.200", 65535, UUID.randomUUID().toString());
		boolean[][] modules = PairingQr.encode(url);
		assertEquals(url, new Decoder().decode(modules).getText());
	}

	@Test
	void hosts() {
		assertTrue(PairingUrl.isValidHost("192.168.1.2"), "an IPv4 address");
		assertTrue(PairingUrl.isValidHost("my-pc.example.com"), "a domain name");
		assertTrue(PairingUrl.isValidHost("fe80::1"), "an IPv6 address");
		assertFalse(PairingUrl.isValidHost("not a host"), "text with spaces");
		assertFalse(PairingUrl.isValidHost(""), "an empty host");
	}
}
