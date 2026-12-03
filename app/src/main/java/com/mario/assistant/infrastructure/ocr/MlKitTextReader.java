package com.mario.assistant.infrastructure.ocr;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import com.mario.assistant.domain.model.TextBlock;
import com.mario.assistant.infrastructure.a11y.A11yScreenshot;
import com.mario.assistant.infrastructure.ui.Diag;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** 截图 + ML Kit 中文识别；串行执行，回调统一回到扫描线程。 */
public final class MlKitTextReader {
    private static final String TAG = "MarioAdDiag";
    /** 单轮截图+识别的正常耗时在百毫秒~秒级；超过该值视为回调失联（真机 2026-11-22 连续收取
     *  ~190 位好友后截图回调一度静默丢失，busy 永真导致所有 tick 静默空转、无任何日志）。 */
    private static final long OCR_TIMEOUT_MS = 6000;

    private final A11yScreenshot screenshots;
    private final Handler handler;
    private TextRecognizer recognizer;
    private boolean busy;
    /** 每个 recognize 轮次自增；看门狗与回调都以代际判断自己是否仍然有效。 */
    private int epoch;

    public MlKitTextReader(A11yScreenshot screenshots, Handler handler) {
        this.screenshots = screenshots;
        this.handler = handler;
    }

    public boolean busy() {
        return busy;
    }

    /** done 收到 null 表示截图或识别失败；screenshotFailure 仅处理截图错误码。 */
    public void recognize(Consumer<List<TextBlock>> done, IntConsumer screenshotFailure) {
        if (Build.VERSION.SDK_INT < 30) {
            done.accept(null);
            return;
        }
        busy = true;
        final int call = ++epoch;
        // 看门狗：回调失联时按失败帧放行，避免 busy 永真卡死整条流水线；晚到的真回调按过期丢弃。
        handler.postDelayed(() -> {
            if (call != epoch || !busy) return;
            busy = false;
            Diag.i(TAG, "OCR watchdog fired: no callback in " + OCR_TIMEOUT_MS + "ms");
            done.accept(null);
        }, OCR_TIMEOUT_MS);
        screenshots.capture(new A11yScreenshot.Callback() {
            @Override public void onBitmap(Bitmap image) {
                if (call != epoch || !busy) {
                    image.recycle();
                    return;
                }
                if (recognizer == null) {
                    recognizer = TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());
                }
                recognizer.process(InputImage.fromBitmap(image, 0))
                        .addOnSuccessListener(text -> handler.post(() -> {
                            if (call != epoch || !busy) return;
                            busy = false;
                            done.accept(toBlocks(text));
                        }))
                        .addOnFailureListener(error -> handler.post(() -> {
                            if (call != epoch || !busy) return;
                            busy = false;
                            done.accept(null);
                        }))
                        .addOnCompleteListener(task -> handler.post(image::recycle));
            }

            @Override public void onFailure(int errorCode) {
                handler.post(() -> {
                    if (call != epoch || !busy) return;
                    busy = false;
                    if (screenshotFailure != null) screenshotFailure.accept(errorCode);
                    else done.accept(null);
                });
            }
        });
    }

    private static List<TextBlock> toBlocks(Text text) {
        List<TextBlock> blocks = new ArrayList<>();
        for (Text.TextBlock block : text.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                Rect rect = line.getBoundingBox();
                if (rect != null) {
                    blocks.add(new TextBlock(line.getText().replace(" ", ""),
                            rect.left, rect.top, rect.right, rect.bottom));
                }
            }
        }
        return blocks;
    }

    public void close() {
        if (recognizer != null) recognizer.close();
    }
}
