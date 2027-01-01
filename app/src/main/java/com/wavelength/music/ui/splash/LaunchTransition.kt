package com.wavelength.music.ui.splash

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.view.View
import android.view.animation.PathInterpolator
import androidx.core.splashscreen.SplashScreen

/** Fade the platform's existing surface when the activity can draw its first frame. */
internal fun SplashScreen.fadeIntoContent(onFinished: () -> Unit) {
    setOnExitAnimationListener { splash ->
        val surface = splash.view
        val fade = ObjectAnimator.ofFloat(surface, View.ALPHA, 1f, 0f).apply {
            duration = 260L
            interpolator = PathInterpolator(.33f, 0f, .20f, 1f)
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    splash.remove()
                    onFinished()
                }
            })
        }
        surface.setOnClickListener { fade.end() }
        fade.start()
    }
}
