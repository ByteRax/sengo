package com.mario.assistant.infrastructure.ocr;

import android.graphics.Bitmap;
import android.os.Build;
import android.os.Handler;
import com.mario.assistant.domain.model.Bounds;
import com.mario.assistant.domain.model.TextBlock;
import com.mario.assistant.infrastructure.a11y.A11yScreenshot;
import com.mario.assistant.infrastructure.ui.Diag;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** 将截图回调与同步识别器接在一起，识别始终离开扫描线程。 */
public final class ScreenshotTextReader implements AutoCloseable {
    private static final String TAG = "MarioOCR";
    private static final long TIMEOUT_MS = 30000;
    private final A11yScreenshot screenshots;
    private final Handler handler;
    private final TextReader reader;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private volatile boolean busy;
    private volatile boolean closed;
    private boolean inferenceStarted;
    private volatile int epoch;

    public ScreenshotTextReader(A11yScreenshot screenshots, Handler handler, TextReader reader) {
        this.screenshots = screenshots;
        this.handler = handler;
        this.reader = reader;
    }

    public boolean busy() { return busy; }

    public void recognize(Consumer<List<TextBlock>> done, IntConsumer screenshotFailure) {
        recognize(null, 0, 0, done, screenshotFailure);
    }

    /** 在同一张截图中同时保留全屏状态锚点与局部按钮结果。 */
    public void recognizeWithRoi(Bounds roi, int screenWidth, int screenHeight,
                                 Consumer<List<TextBlock>> done, IntConsumer screenshotFailure) {
        recognize(roi, screenWidth, screenHeight, done, screenshotFailure);
    }

    private void recognize(Bounds roi, int screenWidth, int screenHeight,
                           Consumer<List<TextBlock>> done, IntConsumer screenshotFailure) {
        if (closed || busy || Build.VERSION.SDK_INT < 30) {
            done.accept(Collections.emptyList());
            return;
        }
        busy = true;
        inferenceStarted = false;
        int call = ++epoch;
        handler.postDelayed(() -> {
            if (call != epoch || !busy || closed) return;
            Diag.e(TAG, "screenshot or inference timed out after " + TIMEOUT_MS + "ms");
            ++epoch;
            // 不再等待业务回调；busy 保持到 native 推理返回，避免堆积待处理截图。
            if (!inferenceStarted) busy = false;
            done.accept(Collections.emptyList());
        }, TIMEOUT_MS);
        try {
            screenshots.capture(new A11yScreenshot.Callback() {
                @Override public void onBitmap(Bitmap image) {
                    if (closed || call != epoch) {
                        image.recycle();
                        return;
                    }
                    if (roi != null && (image.getWidth() != screenWidth || image.getHeight() != screenHeight)) {
                        Diag.e(TAG, "screenshot dimensions " + image.getWidth() + "x" + image.getHeight()
                                + " differ from screen " + screenWidth + "x" + screenHeight);
                        image.recycle();
                        busy = false;
                        done.accept(Collections.emptyList());
                        return;
                    }
                    try {
                        inferenceStarted = true;
                        executor.execute(() -> {
                            List<TextBlock> result;
                            try {
                                result = OcrFrame.read(reader, image, roi);
                                if (roi != null) Diag.i(TAG, "ROI " + roi + " frame results=" + result.size());
                            } catch (RuntimeException | LinkageError e) {
                                Diag.e(TAG, "recognition failed: " + e);
                                result = Collections.emptyList();
                            } finally {
                                image.recycle();
                            }
                            List<TextBlock> blocks = result == null ? Collections.emptyList() : result;
                            handler.post(() -> {
                                busy = false;
                                if (!closed && call == epoch) done.accept(blocks);
                            });
                        });
                    } catch (RuntimeException e) {
                        image.recycle();
                        busy = false;
                        if (!closed && call == epoch) done.accept(Collections.emptyList());
                    }
                }
                @Override public void onFailure(int errorCode) {
                    if (closed || call != epoch) return;
                    busy = false;
                    Diag.e(TAG, "screenshot failed: " + errorCode);
                    if (screenshotFailure != null) screenshotFailure.accept(errorCode);
                    else done.accept(Collections.emptyList());
                }
            });
        } catch (RuntimeException e) {
            busy = false;
            Diag.e(TAG, "screenshot failed: " + e);
            done.accept(Collections.emptyList());
        }
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        ++epoch;
        // 推理结束后再释放会话，避免并发释放 native 对象。
        executor.execute(reader::close);
        executor.shutdown();
    }
}
