package org.fcitx.fcitx5.android.plugin;
import android.os.ParcelFileDescriptor;

interface IQQFavorites {
    void destroy() = 16777114;
    int scan(long since) = 1;
    ParcelFileDescriptor openImage(int index) = 2;
}
