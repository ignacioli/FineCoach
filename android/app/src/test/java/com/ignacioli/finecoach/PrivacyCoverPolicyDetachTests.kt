// fictional-data: no personal data; real window detach lifecycle only.
package com.ignacioli.finecoach

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class PrivacyCoverPolicyDetachTests {
    @Test fun unregisterRemovesListenerFromCurrentObserverAfterFloatingObserverMerge() {
        val controller = Robolectric.buildActivity(Activity::class.java).create()
        val activity = controller.get()
        val policy = PrivacyCoverPolicy(activity)
        val decor = activity.window.decorView
        assertFalse(decor.isAttachedToWindow)
        val floating = decor.viewTreeObserver
        policy.onCreate()
        controller.start().resume().visible()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(decor.isAttachedToWindow)
        val current = decor.viewTreeObserver
        assertNotSame(floating, current)
        assertFalse(floating.isAlive)
        fun count(): Int {
            val listeners = org.robolectric.util.ReflectionHelpers.getField<Any?>(current, "mOnWindowAttachListeners") ?: return 0
            return org.robolectric.util.ReflectionHelpers.callInstanceMethod(listeners, "size")
        }
        val before = count()
        policy.unregisterWindow(activity.window)
        assertEquals(before - 1, count())
        policy.onDestroy()
        controller.pause().stop().destroy()
    }
    @Test fun disposingContentWhileCoveredWindowDetachesDoesNotMutateDecorChildren() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup().visible()
        val activity = controller.get()
        val policy = PrivacyCoverPolicy(activity)
        policy.onCreate()
        val window = activity.window
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val decor = window.decorView as ViewGroup
        assertTrue(decor.isAttachedToWindow)
        var detached = false
        val content = object : View(activity) {
            override fun onDetachedFromWindow() {
                super.onDetachedFromWindow()
                detached = true
                policy.unregisterWindow(window)
            }
        }
        decor.addView(content, 0)
        policy.onPause()
        val cover = requireNotNull(decor.findViewWithTag<View>(PrivacyCoverPolicy.COVER_TAG))
        assertSame(cover, decor.getChildAt(decor.childCount - 1))
        controller.pause().stop().destroy()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(detached)
        // The destroying decor retains its cover; the policy must retain neither window nor cover.
        assertSame(decor, cover.parent)
        val field = PrivacyCoverPolicy::class.java.getDeclaredField("windows").apply { isAccessible = true }
        assertFalse((field.get(policy) as Map<*, *>).containsKey(window))
        policy.onResume()
        policy.onPause()
        assertSame(cover, decor.findViewWithTag<View>(PrivacyCoverPolicy.COVER_TAG))
        policy.onDestroy()
    }
}
