package com.floatspace.app.server;

oneway interface IFloatCallback {
    void onOrientation(int displayId, boolean landscape) = 1;
    void onTaskGone(int displayId) = 2;
}
