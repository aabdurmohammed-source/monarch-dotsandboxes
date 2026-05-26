/*
 * Copyright (c) 2026 American Printing House for the Blind
 * Use of this source code is governed by an MIT-style license that can be found in the LICENSE file.
 */

package org.aph.monarchblocks.games

import android.os.Bundle
import android.util.Log
import android.util.Size
import android.view.KeyEvent
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.humanware.keysoftsdk.selfbrailling.SelfBraillingManager
import com.humanware.keysoftsdk.selfbrailling.aidl.DotsMatrix
import com.humanware.keysoftsdk.selfbrailling.widget.SelfBraillingWidget
import com.humanware.keysoftsdk.translator.Translator
import org.aph.monarchblocks.interfaces.SelfBraillingInterface
import org.aph.monarchblocks.monarch_utils.BrailleUtil
import org.aph.monarchblocks.monarch_utils.Drawing
import org.aph.monarchblocks.monarch_utils.Position

class GridTestActivity : AppCompatActivity(), SelfBraillingInterface {

    override var areServicesBound: Boolean = false
    override lateinit var manager: SelfBraillingManager
    override lateinit var widget: SelfBraillingWidget
    override lateinit var screenDimensions: Size
    override lateinit var brailleScreen: DotsMatrix
    override var mutableLiveDots: MutableLiveData<Array<ByteArray>> = MutableLiveData()
    override var mutableViewedImage: MutableLiveData<Array<ByteArray>> = MutableLiveData()

    private lateinit var translator: Translator

    private var dkeCode: Int = 0
    private var okdCode: Int = 0
    private var lastDeviceId: Int = -1
    private var totalPresses: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        areServicesBound = true
        manager = SelfBraillingManager(this).apply { bindService() }
        widget  = SelfBraillingWidget(this).also { setContentView(it) }
        supportActionBar?.hide()
        mutableViewedImage.observe(this) { widget.refresh(it) }
        mutableLiveDots.observe(this)    { manager.displayDots(it) }
        screenDimensions = Size(manager.brailleDisplayDotsSizeX, manager.brailleDisplayDotsSizeY)
        brailleScreen = DotsMatrix(screenDimensions.height, screenDimensions.width)
        translator = Translator(this).apply { bindService() }
        widget.onSelfBraillingWidgetListener = object : SelfBraillingWidget.OnSelfBraillingWidgetListener {
            override fun onFocused() = show()
            override fun onDoubleTapAtBraillePosition(p0: Int, p1: Int) {}
        }
        lifecycleScope.launch { delay(1000) }.invokeOnCompletion { show() }
    }

    override fun onResume() {
        super.onResume()
        manager.bindService()
        if (!areServicesBound) {
            areServicesBound = true
            translator.bindService()
        }
    }

    override fun onStop() {
        super.onStop()
        if (areServicesBound) {
            areServicesBound = false
            manager.unbindService()
            translator.unbindService()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (areServicesBound) {
            areServicesBound = false
            manager.unbindService()
            translator.unbindService()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        Log.d("LRTest", "DKE code=${event.keyCode} action=${event.action}")
        if (event.action == KeyEvent.ACTION_DOWN) {
            dkeCode = event.keyCode
            totalPresses++
            show()
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        Log.d("LRTest", "OKD code=$keyCode device=${event?.deviceId}")
        okdCode = keyCode
        lastDeviceId = event?.deviceId ?: -1
        show()
        return super.onKeyDown(keyCode, event)
    }

    override fun bindSBServices() { areServicesBound = true; manager.bindService() }
    override fun unbindSBServices() { areServicesBound = false; manager.unbindService() }

    private fun show() {
        clearScreen()
        val d  = BrailleUtil.translate("D:$dkeCode", translator)
        val o  = BrailleUtil.translate("O:$okdCode", translator)
        val id = BrailleUtil.translate("ID:$lastDeviceId", translator)
        val c  = BrailleUtil.translate("N:$totalPresses", translator)
        Drawing.freeformBraille(d,  brailleScreen, Position(0, 0))
        Drawing.freeformBraille(o,  brailleScreen, Position(0, 14))
        Drawing.freeformBraille(id, brailleScreen, Position(0, 28))
        Drawing.freeformBraille(c,  brailleScreen, Position(0, 42))
        refreshScreen()
    }
}
