package com.floatspace.app.server;

import android.view.Surface;
import android.view.MotionEvent;
import com.floatspace.app.server.IFloatCallback;

interface IFloatServer {
    void destroy() = 16777114;
    int create(String name, int w, int h, int dpi, in Surface surface) = 1;
    void setSurface(int id, in Surface surface) = 2;
    void resize(int id, int w, int h, int dpi) = 3;
    void release(int id) = 4;
    void touch(int id, in MotionEvent ev) = 5;
    boolean imeLocal(int id) = 6;
    boolean freeze(int id, int rotation) = 7;
    String list() = 8;
    String takeLog() = 9;
    void setCallback(IFloatCallback cb) = 10;
}
