package com.eaglepoint.campus;

import com.eaglepoint.campus.domain.security.AesExporter;

import org.junit.Test;

import java.io.ByteArrayOutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNotEquals;

public class AesExporterTest {
    @Test public void roundTrip() throws Exception {
        byte[] plain = "hello,world\n1,2\n".getBytes("UTF-8");
        char[] pw = "correct horse battery staple".toCharArray();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        AesExporter.encryptTo(plain, pw.clone(), out);
        byte[] enc = out.toByteArray();
        assertNotEquals(plain.length, enc.length);
        byte[] back = AesExporter.decrypt(enc, pw.clone());
        assertArrayEquals(plain, back);
    }
}
