/*
 * Copyright (c) 2026 American Printing House for the Blind
 * Use of this source code is governed by an MIT-style license that can be found in the LICENSE file.
 */

package org.aph.monarchblocks.games

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.util.Size
import android.view.KeyEvent
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import com.humanware.keysoftsdk.selfbrailling.SelfBraillingManager
import com.humanware.keysoftsdk.selfbrailling.aidl.DotsMatrix
import com.humanware.keysoftsdk.selfbrailling.widget.SelfBraillingWidget
import com.humanware.keysoftsdk.translator.Translator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.aph.monarchblocks.interfaces.SelfBraillingInterface

class DotsAndBoxesActivity : AppCompatActivity(), SelfBraillingInterface {

    // TODO: remove 152/146 workaround and restore standard DPAD_LEFT/RIGHT once firmware bug is fixed.
    private var suppressNextDpadUp   = false
    private var suppressNextDpadDown = false

    // Increment if taps are consistently landing right of where they feel; 0 = no correction.
    private val TOUCH_X_OFFSET = 0

    override var areServicesBound: Boolean = false
    override lateinit var manager: SelfBraillingManager
    override lateinit var widget: SelfBraillingWidget
    override lateinit var screenDimensions: Size
    override lateinit var brailleScreen: DotsMatrix
    override var mutableLiveDots: MutableLiveData<Array<ByteArray>> = MutableLiveData()
    override var mutableViewedImage: MutableLiveData<Array<ByteArray>> = MutableLiveData()

    private lateinit var translator: Translator
    private lateinit var toneGen: ToneGenerator
    private var game = DotsAndBoxesGame()
    private var cursor = CursorPos(LineType.HORIZONTAL, 0, 0)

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
        try {
            toneGen = ToneGenerator(AudioManager.STREAM_ACCESSIBILITY, ToneGenerator.MAX_VOLUME)
        } catch (_: RuntimeException) {
            // device does not support ToneGenerator; playMoveSound no-ops via isInitialized check
        }

        widget.onSelfBraillingWidgetListener = object : SelfBraillingWidget.OnSelfBraillingWidgetListener {
            override fun onFocused() = renderAndRefresh()

            override fun onDoubleTapAtBraillePosition(p0: Int, p1: Int) {
                val adjustedX = (p0 - TOUCH_X_OFFSET).coerceAtLeast(0)
                DotsAndBoxesRenderer.pinToLineSegment(adjustedX, p1, game.COLS, game.ROWS)?.let { seg ->
                    val alreadyClaimed = when (seg.type) {
                        LineType.HORIZONTAL -> game.hLines[seg.row][seg.col]
                        LineType.VERTICAL   -> game.vLines[seg.row][seg.col]
                    }
                    if (!alreadyClaimed && !game.isGameOver) {
                        cursor = seg
                        val completed = game.claimLine(cursor)
                        playMoveSound(completed)
                        renderAndRefresh()
                    }
                }
            }
        }

        lifecycleScope.launch { delay(1000) }.invokeOnCompletion { renderAndRefresh() }
    }

    override fun onResume() {
        super.onResume()
        manager.bindService()
        if (!areServicesBound) {
            areServicesBound = true
            translator.bindService()
            lifecycleScope.launch { delay(1000) }.invokeOnCompletion { renderAndRefresh() }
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
        if (::toneGen.isInitialized) toneGen.release()
        if (areServicesBound) {
            areServicesBound = false
            manager.unbindService()
            translator.unbindService()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> {
                    if (suppressNextDpadUp) { suppressNextDpadUp = false; return true }
                }
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (suppressNextDpadDown) { suppressNextDpadDown = false; return true }
                }
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_PAGE_DOWN -> { moveCursorAndRefresh(Direction.RIGHT); return true }
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_PAGE_UP   -> { moveCursorAndRefresh(Direction.LEFT);  return true }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            152 -> { suppressNextDpadUp   = true; moveCursorAndRefresh(Direction.LEFT)  }
            146 -> { suppressNextDpadDown = true; moveCursorAndRefresh(Direction.RIGHT) }
            KeyEvent.KEYCODE_DPAD_UP   -> moveCursorAndRefresh(Direction.UP)
            KeyEvent.KEYCODE_DPAD_DOWN -> moveCursorAndRefresh(Direction.DOWN)
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_SPACE -> {
                if (game.isGameOver) {
                    game   = DotsAndBoxesGame()
                    cursor = CursorPos(LineType.HORIZONTAL, 0, 0)
                } else {
                    val completed = game.claimLine(cursor)
                    playMoveSound(completed)
                }
                renderAndRefresh()
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun bindSBServices() {
        areServicesBound = true
        manager.bindService()
    }

    override fun unbindSBServices() {
        areServicesBound = false
        manager.unbindService()
    }

    private fun moveCursorAndRefresh(dir: Direction) {
        cursor = moveCursor(cursor, dir, game.ROWS, game.COLS)
        renderAndRefresh()
    }

    private fun renderAndRefresh() {
        clearScreen()
        if (game.isGameOver) {
            DotsAndBoxesRenderer.renderGameOver(game.winner, brailleScreen, translator)
        } else {
            DotsAndBoxesRenderer.render(game, cursor, brailleScreen, translator)
        }
        refreshScreen()
    }

    private fun playMoveSound(boxesCompleted: Int) {
        if (game.isGameOver) {
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 500)
        } else if (boxesCompleted > 0) {
            toneGen.startTone(ToneGenerator.TONE_DTMF_5, 250)
        } else {
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
        }
    }
}
