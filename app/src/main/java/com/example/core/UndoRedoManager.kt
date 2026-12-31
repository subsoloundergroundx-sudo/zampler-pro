package com.example.core

/**
 * Lightweight Command-based Undo/Redo history for audio edits (clip/pad/param edits)
 * and screen/layout deletions or changes. Thread-safe for main-thread Compose dispatch.
 */
interface UndoableCommand {
    val label: String
    fun undo()
    fun redo()
}

class LambdaUndoCommand(
    override val label: String,
    private val undoAction: () -> Unit,
    private val redoAction: () -> Unit
) : UndoableCommand {
    override fun undo() = undoAction()
    override fun redo() = redoAction()
}

class CommandHistory(private val maxEntries: Int = 50) {
    private val undoStack = ArrayDeque<UndoableCommand>()
    private val redoStack = ArrayDeque<UndoableCommand>()

    var version: Int = 0
        private set

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val nextUndoLabel: String? get() = undoStack.lastOrNull()?.label
    val nextRedoLabel: String? get() = redoStack.lastOrNull()?.label

    /** Records a command whose redo effect has already been applied (or will be called by caller). */
    fun push(command: UndoableCommand) {
        if (undoStack.size >= maxEntries) {
            undoStack.removeFirst()
        }
        undoStack.addLast(command)
        redoStack.clear()
        version++
    }

    fun execute(command: UndoableCommand) {
        command.redo()
        push(command)
    }

    fun undo(): UndoableCommand? {
        val cmd = undoStack.removeLastOrNull() ?: return null
        cmd.undo()
        redoStack.addLast(cmd)
        version++
        return cmd
    }

    fun redo(): UndoableCommand? {
        val cmd = redoStack.removeLastOrNull() ?: return null
        cmd.redo()
        undoStack.addLast(cmd)
        version++
        return cmd
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        version++
    }
}
