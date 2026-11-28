package de.dgstudios.iptvstream.core.browser

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Texte und Oberfläche der Tastenübersicht (TV und Handy), ohne fremden Code. */
object BrowserKeyHelp {
    const val TITLE = "Tasten-Hilfe"
    const val PREF = "key_help_shown"

    data class Line(val key: String, val meaning: String)

    fun footer(tv: Boolean): String =
        if (tv) "OK schließt diese Übersicht" else "OK tippen, um zu schließen"

    fun lines(tv: Boolean): List<Line> = if (tv) TV else PHONE

    private val TV = listOf(
        Line("Pfeile", "Zeiger bewegen oder Seite scrollen"),
        Line("OK", "Klicken"),
        Line("OK halten", "Menü für Link oder Bild"),
        Line("Pfeil hoch halten", "In jedem Modus die Adressleiste öffnen (etwa 800 ms; kurz drücken steuert weiter)"),
        Line("Menü-Taste", "Ebenfalls zur Adressleiste; in der Leiste öffnet sie das Menü"),
        Line("Zurück", "Eine Seite zurück, auf der ersten Seite den Browser schließen"),
        Line("Pfeil runter in der Leiste", "Zurück zur Seite, die Leiste verschwindet"),
        Line("Seite hoch / runter", "Seite blättern, falls die Fernbedienung die Tasten hat"),
    )

    private val PHONE = listOf(
        Line("Zurück", "Eine Seite zurück, auf der ersten Seite den Browser schließen"),
        Line("Zurück halten", "Browser sofort schließen"),
        Line("Adressleiste", "Antippen markiert die ganze Adresse"),
        Line("⋮ Menü", "Einstellungen, Tasten-Hilfe und mehr"),
        Line("Leiste", "Beim Scrollen nach unten blendet sie sich aus, oben kommt sie wieder"),
        Line("Video", "Antippen kann das Video sofort im Vollbild öffnen"),
    )

    /**
     * Vollflächiges Overlay: schwarzer Hintergrund, kräftige Farben, große Schrift.
     * [onClose] wird bei OK, Zurück oder (am Handy) einem Tipp außerhalb aufgerufen.
     */
    fun createView(ctx: Context, tv: Boolean, onClose: () -> Unit): View {
        val d = ctx.resources.displayMetrics.density
        val scale = if (tv) 1.0f else 1f
        fun dp(v: Int) = (v * d * scale).toInt()
        fun sp(view: TextView, size: Float) = view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size)

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(0xFF0A0A0A.toInt())
                setStroke(dp(if (tv) 4 else 3), 0xFFFFD60A.toInt())
                cornerRadius = dp(16).toFloat()
            }
            setPadding(dp(if (tv) 28 else 22), dp(if (tv) 16 else 20), dp(if (tv) 28 else 22), dp(if (tv) 20 else 18))
            isClickable = true
        }

        val title = TextView(ctx).apply {
            text = TITLE
            setTextColor(0xFFFFD60A.toInt())
            typeface = Typeface.DEFAULT_BOLD
            sp(this, if (tv) 28f else 22f)
            setPadding(0, 0, 0, dp(4))
        }
        card.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val intro = TextView(ctx).apply {
            text = if (tv) "So bedienst du den Browser mit der Fernbedienung:" else "So bedienst du den Browser am Handy:"
            setTextColor(Color.WHITE)
            sp(this, if (tv) 18f else 15f)
            setPadding(0, 0, 0, dp(if (tv) 8 else 14))
        }
        card.addView(intro)

        for (line in lines(tv)) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(if (tv) 3 else 6), 0, dp(if (tv) 3 else 6))
            }
            val key = TextView(ctx).apply {
                text = line.key
                setTextColor(0xFF000000.toInt())
                typeface = Typeface.DEFAULT_BOLD
                sp(this, if (tv) 16f else 14f)
                background = GradientDrawable().apply {
                    setColor(0xFFFFD60A.toInt())
                    cornerRadius = dp(8).toFloat()
                }
                setPadding(dp(10), dp(if (tv) 5 else 6), dp(10), dp(if (tv) 5 else 6))
            }
            val meaning = TextView(ctx).apply {
                text = line.meaning
                setTextColor(Color.WHITE)
                sp(this, if (tv) 18f else 15f)
                setPadding(dp(16), 0, 0, 0)
            }
            val keyLp = LinearLayout.LayoutParams(if (tv) dp(250) else dp(140), ViewGroup.LayoutParams.WRAP_CONTENT)
            row.addView(key, keyLp)
            row.addView(meaning, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(row)
        }

        val ok = Button(ctx).apply {
            text = "OK"
            setTextColor(0xFF000000.toInt())
            typeface = Typeface.DEFAULT_BOLD
            sp(this, if (tv) 20f else 16f)
            background = GradientDrawable().apply {
                setColor(0xFF14B8A6.toInt())
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(28), dp(10), dp(28), dp(10))
            isFocusable = true
            isFocusableInTouchMode = true
            setOnClickListener { onClose() }
        }
        val okLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(if (tv) 12 else 18)
        }
        card.addView(ok, okLp)

        val foot = TextView(ctx).apply {
            text = footer(tv)
            setTextColor(0xFF14B8A6.toInt())
            gravity = Gravity.CENTER
            sp(this, if (tv) 16f else 13f)
            setPadding(0, dp(if (tv) 6 else 10), 0, dp(if (tv) 4 else 0))
        }
        card.addView(foot)

        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }

        val root = FrameLayout(ctx).apply {
            setBackgroundColor(0xF2000000.toInt())
            isClickable = true
            isFocusable = true
            isFocusableInTouchMode = true
            contentDescription = TITLE
            val pad = dp(if (tv) 40 else 20)
            addView(
                scroll,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply {
                    setMargins(pad, pad, pad, pad)
                },
            )
            setOnClickListener { if (!tv) onClose() }
            setOnKeyListener { _, code, ev ->
                if (ev.action != KeyEvent.ACTION_DOWN || ev.repeatCount != 0) return@setOnKeyListener true
                if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER ||
                    code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A ||
                    code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_BUTTON_B
                ) {
                    onClose()
                }
                true
            }
        }
        root.post { root.requestFocus() }
        return root
    }

    fun showAsDialog(ctx: Context, tv: Boolean): Dialog {
        val d = Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        d.setContentView(createView(ctx, tv) { d.dismiss() })
        d.setCancelable(true)
        d.show()
        return d
    }
}
