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
