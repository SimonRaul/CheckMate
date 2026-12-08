package com.checkmate

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/** Application entry point; boots the Hilt dependency graph. */
@HiltAndroidApp
class CheckMateApp : Application()
