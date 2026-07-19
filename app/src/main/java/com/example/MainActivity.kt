package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import kotlinx.coroutines.launch
import com.example.ui.theme.MyApplicationTheme
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Size
import kotlin.random.Random
import kotlinx.coroutines.isActive

data class MoveRecord(val sequenceNumber: Int, val player: String, val cellIndex: Int)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MyApplicationTheme {
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
          TicTacToeGame(modifier = Modifier.padding(innerPadding))
        }
      }
    }
  }
}

@Composable
fun TicTacToeGame(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("tictactoe_prefs", Context.MODE_PRIVATE) }

    var winsX by remember { mutableIntStateOf(prefs.getInt("winsX", 0)) }
    var winsO by remember { mutableIntStateOf(prefs.getInt("winsO", 0)) }
    var draws by remember { mutableIntStateOf(prefs.getInt("draws", 0)) }

    var board by remember { 
        val savedBoard = prefs.getString("board", null)
        mutableStateOf(if (savedBoard != null) savedBoard.split(",") else List(9) { "" })
    }
    var isXTurn by remember { mutableStateOf(prefs.getBoolean("isXTurn", true)) }
    var winner by remember { mutableStateOf(prefs.getString("winner", null)) }
    var isDraw by remember { mutableStateOf(prefs.getBoolean("isDraw", false)) }
    var gameMode by remember { mutableStateOf(prefs.getString("gameMode", "PvE") ?: "PvE") }
    var difficulty by remember { mutableStateOf(prefs.getString("difficulty", "Medium") ?: "Medium") }

    var moveHistory by remember { 
        val savedHistory = prefs.getString("moveHistory", "")
        val historyList = if (savedHistory.isNullOrEmpty()) emptyList() else {
            savedHistory.split(",").mapNotNull { 
                val parts = it.split("_")
                if (parts.size == 3) MoveRecord(parts[0].toInt(), parts[1], parts[2].toInt()) else null
            }
        }
        mutableStateOf(historyList)
    }

    LaunchedEffect(board, isXTurn, winner, isDraw, gameMode, difficulty, moveHistory, winsX, winsO, draws) {
        prefs.edit()
            .putString("board", board.joinToString(","))
            .putBoolean("isXTurn", isXTurn)
            .putString("winner", winner)
            .putBoolean("isDraw", isDraw)
            .putString("gameMode", gameMode)
            .putString("difficulty", difficulty)
            .putString("moveHistory", moveHistory.joinToString(",") { "${it.sequenceNumber}_${it.player}_${it.cellIndex}" })
            .putInt("winsX", winsX)
            .putInt("winsO", winsO)
            .putInt("draws", draws)
            .apply()
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    
    val toneGenerator = remember { ToneGenerator(AudioManager.STREAM_MUSIC, 100) }
    DisposableEffect(Unit) {
        onDispose {
            toneGenerator.release()
        }
    }

    fun checkWinner(currentBoard: List<String>): String? {
        val winPatterns = listOf(
            listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8), // rows
            listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8), // cols
            listOf(0, 4, 8), listOf(2, 4, 6)                   // diagonals
        )
        for (pattern in winPatterns) {
            val (a, b, c) = pattern
            if (currentBoard[a].isNotEmpty() && currentBoard[a] == currentBoard[b] && currentBoard[a] == currentBoard[c]) {
                return currentBoard[a]
            }
        }
        return null
    }

    fun makeMove(index: Int) {
        if (board[index].isEmpty() && winner == null && !isDraw) {
            val player = if (isXTurn) "X" else "O"
            val newBoard = board.toMutableList()
            newBoard[index] = player
            board = newBoard
            moveHistory = moveHistory + MoveRecord(moveHistory.size + 1, player, index)
            val newWinner = checkWinner(newBoard)
            winner = newWinner
            if (newWinner == null && newBoard.none { it.isEmpty() }) {
                isDraw = true
                draws++
                toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP2, 200)
            } else if (newWinner != null) {
                if (newWinner == "X") winsX++ else winsO++
                toneGenerator.startTone(ToneGenerator.TONE_CDMA_ABBR_ALERT, 300)
            } else {
                isXTurn = !isXTurn
                toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, 100)
            }
        }
    }

    fun onCellClick(index: Int) {
        if (gameMode == "PvE" && !isXTurn) return
        makeMove(index)
    }

    LaunchedEffect(isXTurn, winner, isDraw, gameMode) {
        if (!isXTurn && gameMode == "PvE" && winner == null && !isDraw) {
            kotlinx.coroutines.delay(500)
            val aiMove = getAiMove(board, difficulty)
            if (aiMove != -1) {
                makeMove(aiMove)
            }
        }
    }

    fun resetGame() {
        toneGenerator.startTone(ToneGenerator.TONE_PROP_ACK, 150)
        board = List(9) { "" }
        isXTurn = true
        winner = null
        isDraw = false
        moveHistory = emptyList()
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                drawerContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "MOVE HISTORY",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(16.dp),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                LazyColumn(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    items(moveHistory) { move ->
                        val row = move.cellIndex / 3 + 1
                        val col = move.cellIndex % 3 + 1
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                            Text(
                                text = "Move ${move.sequenceNumber}",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Player ${move.player} ➞ Row $row, Col $col",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }
                    if (moveHistory.isEmpty()) {
                        item {
                            Text(
                                text = "No moves recorded.",
                                modifier = Modifier.padding(vertical = 16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            IconButton(
                onClick = { scope.launch { drawerState.open() } },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Menu,
                    contentDescription = "Open Move History",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Text("X Wins: $winsX", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text("Draws: $draws", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("O Wins: $winsO", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Mode", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ModeButton(text = "PvP", selected = gameMode == "PvP") { gameMode = "PvP"; resetGame() }
                            ModeButton(text = "PvE", selected = gameMode == "PvE") { gameMode = "PvE"; resetGame() }
                        }
                    }
                    if (gameMode == "PvE") {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Difficulty", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(4.dp))
                            var expanded by remember { mutableStateOf(false) }
                            Box {
                                ModeButton(text = difficulty, selected = true) { expanded = true }
                                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    DropdownMenuItem(text = { Text("Easy") }, onClick = { difficulty = "Easy"; expanded = false; resetGame() })
                                    DropdownMenuItem(text = { Text("Medium") }, onClick = { difficulty = "Medium"; expanded = false; resetGame() })
                                    DropdownMenuItem(text = { Text("Hard") }, onClick = { difficulty = "Hard"; expanded = false; resetGame() })
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "TIC TAC TOE",
            style = MaterialTheme.typography.titleMedium,
            letterSpacing = 4.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 32.dp)
        )

        val statusText = when {
            winner != null -> "Pemenang: $winner 🎉"
            isDraw -> "Seri!"
            else -> "Giliran: ${if (isXTurn) "X" else "O"}"
        }

        Text(
            text = statusText.uppercase(),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 2.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 24.dp)
        )

        val dotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)

        // Game Board
        Card(
            shape = RoundedCornerShape(32.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            elevation = CardDefaults.cardElevation(defaultElevation = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier
                .padding(16.dp)
                .drawBehind {
                    val dotRadius = 1.dp.toPx()
                    val spacing = 24.dp.toPx()
                    var y = spacing / 2
                    while (y < size.height) {
                        var x = spacing / 2
                        while (x < size.width) {
                            drawCircle(color = dotColor, radius = dotRadius, center = Offset(x, y))
                            x += spacing
                        }
                        y += spacing
                    }
                }
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                for (row in 0 until 3) {
                    Row {
                        for (col in 0 until 3) {
                            val index = row * 3 + col
                            Box(
                                modifier = Modifier
                                    .size(90.dp)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(MaterialTheme.colorScheme.background)
                                    .clickable { onCellClick(index) }
                                    .testTag("cell_$index"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (board[index].isNotEmpty()) {
                                    Text(
                                        text = board[index],
                                        fontSize = 42.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (board[index] == "X") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(48.dp))

        Button(
            onClick = { resetGame() },
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .height(56.dp)
                .testTag("reset_button")
        ) {
            Text(
                text = "RESET GAME", 
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }
            }
            if (winner != null) {
                ConfettiAnimation()
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun TicTacToePreview() {
  MyApplicationTheme {
    TicTacToeGame()
  }
}

@Composable
fun ModeButton(text: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        ),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        modifier = Modifier.height(32.dp)
    ) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

fun getAiMove(board: List<String>, difficulty: String): Int {
    val emptyCells = board.mapIndexedNotNull { index, s -> if (s.isEmpty()) index else null }
    if (emptyCells.isEmpty()) return -1

    return when (difficulty) {
        "Easy" -> emptyCells.random()
        "Medium" -> {
            if (Math.random() < 0.5) {
                getHardMove(board)
            } else {
                emptyCells.random()
            }
        }
        "Hard" -> getHardMove(board)
        else -> emptyCells.random()
    }
}

fun getHardMove(board: List<String>): Int {
    val emptyCells = board.mapIndexedNotNull { index, s -> if (s.isEmpty()) index else null }
    if (emptyCells.size == 9) return listOf(0, 2, 4, 6, 8).random()
    if (emptyCells.size == 8 && board[4].isEmpty()) return 4

    var bestScore = Int.MIN_VALUE
    var bestMove = -1

    for (cell in emptyCells) {
        val newBoard = board.toMutableList()
        newBoard[cell] = "O"
        val score = minimax(newBoard, 0, false)
        if (score > bestScore) {
            bestScore = score
            bestMove = cell
        }
    }
    return bestMove
}

fun minimax(board: List<String>, depth: Int, isMaximizing: Boolean): Int {
    val winner = checkWinnerForAI(board)
    if (winner == "O") return 10 - depth
    if (winner == "X") return depth - 10
    if (board.none { it.isEmpty() }) return 0

    val emptyCells = board.mapIndexedNotNull { index, s -> if (s.isEmpty()) index else null }

    if (isMaximizing) {
        var bestScore = Int.MIN_VALUE
        for (cell in emptyCells) {
            val newBoard = board.toMutableList()
            newBoard[cell] = "O"
            val score = minimax(newBoard, depth + 1, false)
            bestScore = maxOf(bestScore, score)
        }
        return bestScore
    } else {
        var bestScore = Int.MAX_VALUE
        for (cell in emptyCells) {
            val newBoard = board.toMutableList()
            newBoard[cell] = "X"
            val score = minimax(newBoard, depth + 1, true)
            bestScore = minOf(bestScore, score)
        }
        return bestScore
    }
}

fun checkWinnerForAI(currentBoard: List<String>): String? {
    val winPatterns = listOf(
        listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8), // rows
        listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8), // cols
        listOf(0, 4, 8), listOf(2, 4, 6)                   // diagonals
    )
    for (pattern in winPatterns) {
        val (a, b, c) = pattern
        if (currentBoard[a].isNotEmpty() && currentBoard[a] == currentBoard[b] && currentBoard[a] == currentBoard[c]) {
            return currentBoard[a]
        }
    }
    return null
}

@Composable
fun ConfettiAnimation() {
    var particles by remember { mutableStateOf(emptyList<ConfettiParticle>()) }
    
    LaunchedEffect(Unit) {
        val colors = listOf(Color.Red, Color.Green, Color.Blue, Color.Yellow, Color.Magenta, Color.Cyan)
        val newParticles = List(100) {
            ConfettiParticle(
                x = Random.nextFloat(),
                y = Random.nextFloat() * -1f,
                vx = Random.nextFloat() * 0.2f - 0.1f,
                vy = Random.nextFloat() * 0.5f + 0.2f,
                color = colors.random(),
                size = Random.nextFloat() * 20f + 10f
            )
        }
        particles = newParticles
        
        while(isActive) {
            withFrameNanos { 
                particles = particles.map { p ->
                    val newY = p.y + p.vy * 0.016f
                    val newX = p.x + p.vx * 0.016f
                    p.copy(
                        x = newX,
                        y = if (newY > 1.2f) Random.nextFloat() * -0.2f else newY
                    )
                }
            }
        }
    }
    
    Canvas(modifier = Modifier.fillMaxSize()) {
        particles.forEach { p ->
            drawCircle(
                color = p.color,
                radius = p.size,
                center = Offset(p.x * size.width, p.y * size.height)
            )
        }
    }
}

data class ConfettiParticle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val color: Color,
    val size: Float
)
