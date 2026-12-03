package com.mario.assistant;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.AssetManager;
import android.util.Log;
import androidx.test.platform.app.InstrumentationRegistry;
import com.mario.assistant.domain.model.Bounds;
import com.mario.assistant.domain.model.TextBlock;
import com.mario.assistant.infrastructure.ocr.PaddleOcrTextReader;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;

/** 设备上的独立合成图片测试，不访问支付宝或发起手势。 */
public class OcrDeviceTest {
    @Test public void testRgb565InputIsNotRecycled() {
        Bitmap image = Bitmap.createBitmap(480, 210, Bitmap.Config.RGB_565);
        Canvas canvas = new Canvas(image);
        canvas.drawColor(Color.WHITE);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTextSize(75);
        canvas.drawText("一键收", 100, 130, paint);
        PaddleOcrTextReader reader = new PaddleOcrTextReader(InstrumentationRegistry.getInstrumentation().getTargetContext());
        try {
            assertFalse(reader.readText(image).isEmpty());
            assertFalse(image.isRecycled());
        } finally {
            reader.close();
            image.recycle();
        }
    }
    @Test public void testMissingModelsFailSafely() {
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Context test = InstrumentationRegistry.getInstrumentation().getContext();
        Context missingAssets = new ContextWrapper(target) {
            @Override public Context getApplicationContext() { return this; }
            @Override public AssetManager getAssets() { return test.getAssets(); }
        };
        Bitmap image = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        PaddleOcrTextReader reader = new PaddleOcrTextReader(missingAssets);
        try {
            assertTrue("missing models must return no results", reader.readText(image).isEmpty());
            assertFalse("missing models must leave the engine unavailable", reader.isReady());
            assertTrue("subsequent calls must remain safe", reader.readText(image).isEmpty());
            assertFalse("caller bitmap must remain usable", image.isRecycled());
        } finally {
            reader.close();
            image.recycle();
        }
    }
    @Test public void testRepeatedInferenceAndClose() {
        Bitmap image = Bitmap.createBitmap(480, 210, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        canvas.drawColor(Color.WHITE);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTextSize(75);
        canvas.drawText("一键收", 100, 130, paint);
        PaddleOcrTextReader reader = new PaddleOcrTextReader(InstrumentationRegistry.getInstrumentation().getTargetContext());
        try {
            for (int i = 0; i < 20; i++) {
                assertFalse("Repeated inference failed at " + i, reader.readText(image).isEmpty());
                if (i == 0 || i == 9 || i == 19) {
                    Log.i("MarioOCRTest", "iteration=" + i + " nativeHeapBytes="
                            + android.os.Debug.getNativeHeapAllocatedSize());
                }
            }
        } finally {
            reader.close();
            reader.close();
            image.recycle();
        }
    }
    @Test public void testScreenScalePage() {
        Bitmap image = Bitmap.createBitmap(1200, 2608, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        canvas.drawColor(Color.WHITE);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTextSize(45);
        canvas.drawText("好友的森林", 80, 260, paint);
        canvas.drawText("用道具", 930, 950, paint);
        canvas.drawText("浇水", 930, 1100, paint);
        canvas.drawText("留言", 930, 1250, paint);
        canvas.drawText("一键收", 930, 1500, paint);
        canvas.drawText("上划找更多能量", 400, 2350, paint);
        PaddleOcrTextReader reader = new PaddleOcrTextReader(InstrumentationRegistry.getInstrumentation().getTargetContext());
        try {
            List<TextBlock> full = reader.readText(image);
            List<TextBlock> local = reader.readText(image, new Bounds(888, 391, 1200, 2347));
            boolean target = false;
            for (TextBlock block : local) {
                Log.i("MarioOCRTest", "screen ROI " + block.text + " "
                        + new Bounds(block.left, block.top, block.right, block.bottom));
                if (block.text.replace(" ", "").equals("一键收")) target = true;
            }
            assertTrue("Full screen must contain recognized text", !full.isEmpty());
            assertTrue("Screen-scale ROI must find collect", target);
        } finally {
            reader.close();
            image.recycle();
        }
    }

    @Test public void testOfflineChineseAndRoiCoordinates() {
        Bitmap image = Bitmap.createBitmap(1000, 500, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        canvas.drawColor(Color.WHITE);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTextSize(80);
        canvas.drawText("一键收", 620, 300, paint);
        PaddleOcrTextReader reader = new PaddleOcrTextReader(InstrumentationRegistry.getInstrumentation().getTargetContext());
        try {
            long start = android.os.SystemClock.elapsedRealtime();
            List<TextBlock> blocks = reader.readText(image, new Bounds(500, 150, 980, 360));
            Log.i("MarioOCRTest", "elapsedMs=" + (android.os.SystemClock.elapsedRealtime() - start));
            assertTrue("OCR engine must initialize", reader.isReady());
            boolean found = false;
            for (TextBlock block : blocks) {
                Log.i("MarioOCRTest", block.text + " " + new Bounds(block.left, block.top, block.right, block.bottom)
                        + " confidence=" + block.confidence);
                if (block.text.replace(" ", "").contains("一键收")
                        && block.left >= 500 && block.top >= 150
                        && block.right <= 980 && block.bottom <= 360) found = true;
            }
            assertTrue("Chinese text must be found at full-screen ROI coordinates", found);
            for (int i = 0; i < 5; i++) {
                start = android.os.SystemClock.elapsedRealtime();
                List<TextBlock> warm = reader.readText(image, new Bounds(500, 150, 980, 360));
                Log.i("MarioOCRTest", "warm=" + i + " elapsedMs="
                        + (android.os.SystemClock.elapsedRealtime() - start) + " lines=" + warm.size());
                assertTrue("Warm inference must keep recognizing text", !warm.isEmpty());
            }
        } finally {
            reader.close();
            image.recycle();
        }
    }
}
