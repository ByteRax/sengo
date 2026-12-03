package com.mario.assistant.infrastructure.ocr;

import android.graphics.Bitmap;
import com.mario.assistant.domain.model.Bounds;
import com.mario.assistant.domain.model.TextBlock;
import java.util.List;

/** 离线识别器；局部识别结果始终使用完整截图的坐标。 */
public interface TextReader extends AutoCloseable {
    List<TextBlock> readText(Bitmap bitmap);
    List<TextBlock> readText(Bitmap fullBitmap, Bounds roi);
    boolean isReady();
    @Override void close();
}
