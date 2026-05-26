/*
 * Copyright (c) 2026 American Printing House for the Blind
 * Use of this source code is governed by an MIT-style license that can be found in the LICENSE file.
 */

package org.aph.monarchblocks.games

import com.humanware.keysoftsdk.selfbrailling.aidl.DotsMatrix
import com.humanware.keysoftsdk.translator.Translator
import org.aph.monarchblocks.PIN_DOWN
import org.aph.monarchblocks.PIN_UP
import org.aph.monarchblocks.SCREEN_HEIGHT
import org.aph.monarchblocks.SCREEN_WIDTH
import org.aph.monarchblocks.monarch_utils.BrailleUtil
import org.aph.monarchblocks.monarch_utils.CustomGraphicsFunc
import org.aph.monarchblocks.monarch_utils.Drawing
import org.aph.monarchblocks.monarch_utils.Position

object DotsAndBoxesRenderer {

    private const val GRID_START_X = 16
    private const val GRID_START_Y = 4
    private const val BOX_STEP = 8
    // P1 cursor = dots 1,2,3,5 = U+2817; P2 cursor = dots 2,4,5,6 = U+283A
    private const val BRAILLE_P1 = '⠗'
    private const val BRAILLE_P2 = '⠺'

    fun render(game: DotsAndBoxesGame, cursor: CursorPos, screen: DotsMatrix, translator: Translator) {
        val solidBox  = DotsMatrix(Array(8) { ByteArray(8) { PIN_UP } })
        val hLine     = DotsMatrix(Array(1) { ByteArray(7) { PIN_UP } })
        val vLine     = DotsMatrix(Array(7) { ByteArray(1) { PIN_UP } })
        val singlePin = DotsMatrix(arrayOf(byteArrayOf(PIN_UP)))

        // 1. Claimed box fills — all 64 pins raised
        for (r in 0 until game.ROWS)
            for (c in 0 until game.COLS)
                if (game.boxes[r][c] != null)
                    screen.include(solidBox, GRID_START_X + c * BOX_STEP, GRID_START_Y + r * BOX_STEP)

        // 2. Claimed H-lines (7 wide × 1 tall)
        for (r in 0..game.ROWS) {
            val ly = GRID_START_Y + r * BOX_STEP
            if (ly >= SCREEN_HEIGHT) continue
            for (c in 0 until game.COLS)
                if (game.hLines[r][c])
                    screen.include(hLine, GRID_START_X + c * BOX_STEP + 1, ly)
        }

        // 3. Claimed V-lines (1 wide × 7 tall)
        for (r in 0 until game.ROWS)
            for (c in 0..game.COLS)
                if (game.vLines[r][c])
                    screen.include(vLine, GRID_START_X + c * BOX_STEP, GRID_START_Y + r * BOX_STEP + 1)

        // 4. Plus-shaped markers at all visible grid intersections
        for (r in 0..game.ROWS) {
            val dy = GRID_START_Y + r * BOX_STEP
            if (dy >= SCREEN_HEIGHT) continue
            for (c in 0..game.COLS) {
                val dx = GRID_START_X + c * BOX_STEP
                screen.include(singlePin, dx, dy)
                if (dy > 0)                 screen.include(singlePin, dx,     dy - 1)
                if (dy < SCREEN_HEIGHT - 1) screen.include(singlePin, dx,     dy + 1)
                if (dx > 0)                 screen.include(singlePin, dx - 1, dy    )
                if (dx < SCREEN_WIDTH - 1)  screen.include(singlePin, dx + 1, dy    )
            }
        }

        // 5. Cursor: braille letter centered on the hovered line segment
        val cursorChar = if (game.currentPlayer == Player.ONE) BRAILLE_P1 else BRAILLE_P2
        val cursorCell = DotsMatrix(Drawing.brailleCellFromCharacter(cursorChar))
        when (cursor.type) {
            LineType.HORIZONTAL ->
                screen.include(cursorCell, GRID_START_X + cursor.col * BOX_STEP + 4, GRID_START_Y + cursor.row * BOX_STEP)
            LineType.VERTICAL ->
                screen.include(cursorCell, GRID_START_X + cursor.col * BOX_STEP, GRID_START_Y + cursor.row * BOX_STEP + 3)
        }

    }

    fun renderGameOver(winner: Player?, screen: DotsMatrix, translator: Translator) {
        val text = when (winner) {
            Player.ONE -> "P1 WINS"
            Player.TWO -> "P2 WINS"
            null       -> "DRAW"
        }
        val titleGraphic = CustomGraphicsFunc.sentenceToFancyFontGraphic(text)
        if (titleGraphic != null) {
            val xOff = CustomGraphicsFunc.calculateImageCenterOffset(titleGraphic.numberOfColumns, SCREEN_WIDTH)
            screen.include(titleGraphic, xOff, 16)
        }
        val pressEnter = BrailleUtil.translate("press enter to play again", translator)
        Drawing.freeformBraille(pressEnter, screen, Position(0, 28), center = true)
    }

    fun pinToLineSegment(px: Int, py: Int, cols: Int, rows: Int): CursorPos? {
        if (py < GRID_START_Y) return null

        val gy     = (py - GRID_START_Y).coerceAtMost(rows * BOX_STEP)
        val gx     = (px - GRID_START_X).coerceIn(0, cols * BOX_STEP)
        val dotCol = gx / BOX_STEP
        val dotRow = gy / BOX_STEP
        val subX   = gx % BOX_STEP
        val subY   = gy % BOX_STEP

        val distH = minOf(subY, BOX_STEP - subY)
        val distV = minOf(subX, BOX_STEP - subX)

        return if (distH <= distV) {
            val row = if (subY * 2 <= BOX_STEP) dotRow else dotRow + 1
            if (row <= rows && dotCol < cols) CursorPos(LineType.HORIZONTAL, row, dotCol) else null
        } else {
            val col = if (subX * 2 <= BOX_STEP) dotCol else dotCol + 1
            if (dotRow < rows && col <= cols) CursorPos(LineType.VERTICAL, dotRow, col) else null
        }
    }
}
