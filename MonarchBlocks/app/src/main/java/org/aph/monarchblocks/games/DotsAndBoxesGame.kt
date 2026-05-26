/*
 * Copyright (c) 2026 American Printing House for the Blind
 * Use of this source code is governed by an MIT-style license that can be found in the LICENSE file.
 */

package org.aph.monarchblocks.games

enum class Player { ONE, TWO }
enum class LineType { HORIZONTAL, VERTICAL }
enum class Direction { UP, DOWN, LEFT, RIGHT }
data class CursorPos(var type: LineType, var row: Int, var col: Int)

class DotsAndBoxesGame(val ROWS: Int = 4, val COLS: Int = 8) {
    val hLines: Array<BooleanArray> = Array(ROWS + 1) { BooleanArray(COLS) }
    val vLines: Array<BooleanArray> = Array(ROWS) { BooleanArray(COLS + 1) }
    val boxes: Array<Array<Player?>> = Array(ROWS) { arrayOfNulls(COLS) }
    var currentPlayer: Player = Player.ONE
    var scoreOne: Int = 0
    var scoreTwo: Int = 0
    var isGameOver: Boolean = false
    var winner: Player? = null

    fun claimLine(cursor: CursorPos): Int {
        val alreadyClaimed = when (cursor.type) {
            LineType.HORIZONTAL -> hLines[cursor.row][cursor.col]
            LineType.VERTICAL -> vLines[cursor.row][cursor.col]
        }
        if (alreadyClaimed) return 0

        when (cursor.type) {
            LineType.HORIZONTAL -> hLines[cursor.row][cursor.col] = true
            LineType.VERTICAL -> vLines[cursor.row][cursor.col] = true
        }

        val completed = checkAdjacentBoxes(cursor)
        if (completed == 0) {
            currentPlayer = if (currentPlayer == Player.ONE) Player.TWO else Player.ONE
        }
        if (scoreOne + scoreTwo == ROWS * COLS) {
            isGameOver = true
            winner = when {
                scoreOne > scoreTwo -> Player.ONE
                scoreTwo > scoreOne -> Player.TWO
                else -> null
            }
        }
        return completed
    }

    private fun checkAdjacentBoxes(cursor: CursorPos): Int {
        val candidates = when (cursor.type) {
            LineType.HORIZONTAL -> listOf(cursor.row - 1 to cursor.col, cursor.row to cursor.col)
            LineType.VERTICAL -> listOf(cursor.row to cursor.col - 1, cursor.row to cursor.col)
        }
        var count = 0
        for ((r, c) in candidates) {
            if (r in 0 until ROWS && c in 0 until COLS && boxes[r][c] == null) {
                if (hLines[r][c] && hLines[r + 1][c] && vLines[r][c] && vLines[r][c + 1]) {
                    boxes[r][c] = currentPlayer
                    if (currentPlayer == Player.ONE) scoreOne++ else scoreTwo++
                    count++
                }
            }
        }
        return count
    }
}

fun moveCursor(cur: CursorPos, direction: Direction, rows: Int, cols: Int): CursorPos {
    return when (cur.type) {
        LineType.HORIZONTAL -> when (direction) {
            Direction.RIGHT -> if (cur.col < cols - 1) cur.copy(col = cur.col + 1) else cur
            Direction.LEFT  -> if (cur.col > 0) cur.copy(col = cur.col - 1) else cur
            Direction.DOWN  -> if (cur.row < rows) CursorPos(LineType.VERTICAL, cur.row, cur.col) else cur
            Direction.UP    -> if (cur.row > 0) CursorPos(LineType.VERTICAL, cur.row - 1, cur.col) else cur
        }
        LineType.VERTICAL -> when (direction) {
            Direction.DOWN  -> if (cur.row < rows - 1) cur.copy(row = cur.row + 1) else cur
            Direction.UP    -> if (cur.row > 0) cur.copy(row = cur.row - 1) else cur
            Direction.RIGHT -> if (cur.col < cols) CursorPos(LineType.HORIZONTAL, cur.row, cur.col) else cur
            Direction.LEFT  -> if (cur.col > 0) CursorPos(LineType.HORIZONTAL, cur.row, cur.col - 1) else cur
        }
    }
}
