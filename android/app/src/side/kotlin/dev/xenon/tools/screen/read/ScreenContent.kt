package dev.xenon.tools.screen.read

import android.graphics.PointF
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import org.json.JSONArray
import org.json.JSONObject

// centreNow is where a node's middle is on the screen now, which may differ
// from its element's centre when the screen was read.
fun AccessibilityNodeInfo.centreNow(): PointF {
    val bounds = Rect()
    getBoundsInScreen(bounds)
    return PointF(bounds.exactCenterX(), bounds.exactCenterY())
}

// ScreenContent is the app in front and its elements, named e1, e2, … until
// the next read.
data class ScreenContent(val inFront: String, val elements: Map<String, Element>) {
    // Element is one thing on the screen, named by its ref. Its node performs
    // its own actions; centre is where it was when read, in screen pixels.
    data class Element(
        val ref: String,
        val node: AccessibilityNodeInfo,
        val kind: String,
        val label: String,
        val actions: List<String>,
        val centre: PointF
    ) {
        // line describes the element to the model, as e3 Button “Send” invoke.
        fun line(): String {
            val parts = buildList {
                add(ref)
                add(kind)
                if (label.isNotEmpty()) add("“$label”")
                if (actions.isNotEmpty()) add(actions.joinToString(","))
            }
            return parts.joinToString(" ")
        }
    }

    // find takes a ref, or else an element's label: an exact match first, then
    // one that contains it.
    fun find(target: String): Element {
        elements[target]?.let { return it }
        if (isRef(target)) error("There is no $target on the latest screen. Read the screen again.")
        return elements.values.firstOrNull { it.label.equals(target, ignoreCase = true) }
            ?: elements.values.firstOrNull { it.label.contains(target, ignoreCase = true) }
            ?: error("Nothing called “$target” is on the screen.")
    }

    fun json(into: JSONObject = JSONObject()): JSONObject {
        val lines = elements.values.map { it.line() }
        return into.put("in_front", inFront).put("elements", JSONArray(lines))
    }

    companion object {
        private const val LONGEST_LABEL = 120
        private val REF = Regex("e\\d+")

        fun isRef(text: String) = text.matches(REF)

        fun read(root: AccessibilityNodeInfo, inFront: String): ScreenContent {
            val found = mutableListOf<Element>()
            collect(root, insideTappable = false, found)
            return ScreenContent(inFront, found.associateBy { it.ref })
        }

        // collect lists the shown nodes a person can act on or read. Text inside
        // a tappable node labels that node rather than standing on its own.
        private fun collect(
            node: AccessibilityNodeInfo,
            insideTappable: Boolean,
            into: MutableList<Element>
        ) {
            val tappable = node.isClickable || node.isLongClickable
            val actions = buildList {
                if (tappable) add("invoke")
                if (node.isEditable) add("edit")
                if (node.isScrollable) add("scroll")
            }
            val own = label(node)
            val readable = own.isNotEmpty() && !insideTappable
            if (node.isVisibleToUser && (actions.isNotEmpty() || readable)) {
                val text = if (own.isEmpty() && tappable) childLabels(node) else own
                val kind = node.className?.toString()?.substringAfterLast('.').orEmpty()
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                val ref = "e${into.size + 1}"
                into +=
                    Element(
                        ref,
                        node,
                        kind,
                        text.take(LONGEST_LABEL),
                        actions,
                        PointF(bounds.exactCenterX(), bounds.exactCenterY())
                    )
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                collect(child, insideTappable || tappable, into)
            }
        }

        // childLabels names a tappable node without text of its own, such as a
        // list row, by the text inside it.
        private fun childLabels(node: AccessibilityNodeInfo): String {
            val labels = mutableListOf<String>()
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                val label = label(child).ifEmpty { childLabels(child) }
                if (label.isNotEmpty()) labels += label
            }
            return labels.joinToString(" · ")
        }

        // label joins what a node says about itself: its text, description,
        // state, and its hint while the field is empty.
        private fun label(node: AccessibilityNodeInfo): String {
            val compat = AccessibilityNodeInfoCompat.wrap(node)
            val text = if (compat.isShowingHintText) null else node.text
            val hint = if (text.isNullOrEmpty()) compat.hintText else null
            return listOf(text, node.contentDescription, compat.stateDescription, hint)
                .mapNotNull { it?.toString()?.replace('\n', ' ')?.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .joinToString(" · ")
        }
    }
}
