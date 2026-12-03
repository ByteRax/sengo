package com.mario.assistant.infrastructure.ocr;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static org.junit.Assert.*;

public class ModelIntegrityTest {
    @Test public void checksContentRatherThanPresence() throws Exception {
        String sha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        assertTrue(ModelIntegrity.matches(new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8)), sha));
        assertFalse(ModelIntegrity.matches(new ByteArrayInputStream("abd".getBytes(StandardCharsets.UTF_8)), sha));
    }
}
