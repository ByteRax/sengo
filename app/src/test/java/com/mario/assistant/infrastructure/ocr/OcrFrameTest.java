package com.mario.assistant.infrastructure.ocr;

import android.graphics.Bitmap;
import com.mario.assistant.domain.model.Bounds;
import com.mario.assistant.domain.model.TextBlock;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class OcrFrameTest {
    private static final Bounds ROI = new Bounds(700, 300, 1200, 2000);
    private static TextBlock box(String text) { return new TextBlock(text, 800, 500, 1000, 550); }

    private static final class FakeReader implements TextReader {
        List<TextBlock> full = Collections.emptyList();
        List<TextBlock> local = Collections.emptyList();
        boolean ready = true;
        boolean failLocal;
        int localCalls;
        public List<TextBlock> readText(Bitmap image) { return full; }
        public List<TextBlock> readText(Bitmap image, Bounds roi) {
            localCalls++;
            if (failLocal) ready = false;
            return local;
        }
        public boolean isReady() { return ready; }
        public void close() { }
    }

    @Test public void unavailableOrEmptyReaderReturnsEmptyFrame() {
        FakeReader reader = new FakeReader();
        assertTrue(OcrFrame.read(reader, null, ROI).isEmpty());
        reader.full = Collections.singletonList(box("用道具"));
        reader.ready = false;
        assertTrue(OcrFrame.read(reader, null, ROI).isEmpty());
        assertEquals(0, reader.localCalls);
    }

    @Test public void localFailureDoesNotBecomeAValidEmptyPage() {
        FakeReader reader = new FakeReader();
        reader.full = Collections.singletonList(box("用道具"));
        reader.failLocal = true;
        assertTrue(OcrFrame.read(reader, null, ROI).isEmpty());
    }

    @Test public void emptyLocalResultRetainsPageAnchor() {
        FakeReader reader = new FakeReader();
        reader.full = Arrays.asList(box("用道具"), box("一键收"));
        List<TextBlock> result = OcrFrame.read(reader, null, ROI);
        assertEquals(1, result.size());
        assertEquals("用道具", result.get(0).text);
    }

    @Test public void dialogKeepsFullFrameAndSkipsLocalInference() {
        FakeReader reader = new FakeReader();
        reader.full = Arrays.asList(box("限时双击卡"), box("立即使用"));
        assertSame(reader.full, OcrFrame.read(reader, null, ROI));
        assertEquals(0, reader.localCalls);
    }

    @Test public void localTargetReplacesFullScreenCandidate() {
        FakeReader reader = new FakeReader();
        reader.full = Arrays.asList(box("用道具"), box("一键收"));
        TextBlock target = box("一 键 收");
        reader.local = Collections.singletonList(target);
        List<TextBlock> result = OcrFrame.read(reader, null, ROI);
        assertEquals(2, result.size());
        assertSame(target, result.get(1));
    }
}
