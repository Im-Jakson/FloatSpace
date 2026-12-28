package android.app;

import android.content.ComponentName;

/**
 * Cetakan kompilasi untuk kelas sistem android.app.TaskStackListener. Saat berjalan, sistem memakai kelas aslinya
 * (kelas sistem selalu didahulukan), jadi isi di sini tidak pernah dipakai. Hanya supaya kode bisa dikompilasi.
 */
public class TaskStackListener extends android.os.Binder {
    public void onTaskCreated(int taskId, ComponentName componentName) {}
    public void onTaskRemovalStarted(ActivityManager.RunningTaskInfo taskInfo) {}
    public void onTaskDisplayChanged(int taskId, int newDisplayId) {}
    public void onTaskMovedToFront(ActivityManager.RunningTaskInfo taskInfo) {}
    public void onTaskRequestedOrientationChanged(int taskId, int requestedOrientation) {}
    public void onActivityRequestedOrientationChanged(int taskId, int requestedOrientation) {}
}
