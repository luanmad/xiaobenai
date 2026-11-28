package com.gglai.android.xiaoben;

import android.app.Application;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;

/** 全局崩溃捕获：把异常栈写入私有目录，下次启动时展示，方便定位。 */
public class App extends Application {

    public static final String CRASH_FILE = "last_crash.txt";

    @Override
    public void onCreate() {
        super.onCreate();
        Store.init(this);
        WrongBook.init(this);
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter();
                sw.write("线程: " + t.getName() + "\n");
                e.printStackTrace(new PrintWriter(sw));
                File f = new File(getFilesDir(), CRASH_FILE);
                java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
                fo.write(sw.toString().getBytes("UTF-8"));
                fo.close();
            } catch (Throwable ignored) {
            }
            if (prev != null) prev.uncaughtException(t, e);
        });
    }
}
