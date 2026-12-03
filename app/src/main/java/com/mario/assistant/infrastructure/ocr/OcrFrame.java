package com.mario.assistant.infrastructure.ocr;

import android.graphics.Bitmap;
import com.mario.assistant.domain.forest.EnergyPagePolicy;
import com.mario.assistant.domain.model.Bounds;
import com.mario.assistant.domain.model.TextBlock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 同一截图的全屏状态及局部目标；不可用的识别器返回空帧。 */
final class OcrFrame {
    private OcrFrame() { }

    static List<TextBlock> read(TextReader reader, Bitmap image, Bounds roi) {
        List<TextBlock> full = reader.readText(image);
        if (full == null || full.isEmpty() || !reader.isReady()) return Collections.emptyList();
        if (roi == null) return full;
        List<String> texts = new ArrayList<>();
        for (TextBlock box : full) if (box != null && box.text != null) texts.add(box.text);
        if (EnergyPagePolicy.isWateringPanel(texts) || EnergyPagePolicy.isDoubleClickCardDialog(texts)
                || EnergyPagePolicy.isMessagePanel(texts) || EnergyPagePolicy.isRewardSheet(texts)) return full;
        List<TextBlock> local = reader.readText(image, roi);
        if (local == null || !reader.isReady()) return Collections.emptyList();
        List<TextBlock> result = new ArrayList<>();
        for (TextBlock box : full) {
            if (box != null && !EnergyPagePolicy.isCollectAll(box.text)) result.add(box);
        }
        result.addAll(local);
        return result;
    }
}
