package it.triplette.polygenwatch.widget

import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.widget.RemoteViews
import androidx.annotation.IdRes

/**
 * Sends a drawn bitmap to the launcher as an [Icon]. HyperOS 4's launcher applies RemoteViews
 * with its own code and takes a setImageViewBitmap of the same size as "no change", so a face
 * redrawn every minute would keep its first picture forever. Icons are always repainted.
 */
fun RemoteViews.setDrawnImage(@IdRes viewId: Int, bitmap: Bitmap) =
    setImageViewIcon(viewId, Icon.createWithBitmap(bitmap))
