package com.gglai.android.xiaoben;

/** 云 OCR 的统一结果结构（本地 PaddleOCR 已移除，只保留数据结构给云实现用）。 */
public class Ocr {

    public static class Line {
        public String text = "";
        public float score = 1f;
        public int[] box = new int[4];

        public Line() {
        }

        public Line(String text) {
            this.text = text;
        }
    }
}
