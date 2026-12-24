package com.example.accessoriesmanager.ui

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.accessoriesmanager.R
import com.google.android.material.button.MaterialButton
import kotlin.math.abs
import kotlin.math.min

/**
 * Tutorial paso a paso: oscurece la pantalla, deja a la vista el elemento del paso actual y muestra
 * un cuadro con Atrás / Siguiente / Saltar (el último dice Entendido).
 *
 * Es una vista encima de todo (se agrega al contenido de la actividad), así que mientras está
 * abierta no se puede tocar la app de abajo. [onFinish] se llama al terminar o al saltarlo.
 */
@SuppressLint("ViewConstructor")
class TourOverlay private constructor(
    private val activity: AppCompatActivity,
    private val steps: List<TourStep>,
    private val onFinish: () -> Unit
) : FrameLayout(activity) {

    private val density = resources.displayMetrics.density
    private val gap = (16 * density).toInt()
    private val holePadding = 6 * density
    private val holeRadius = 12 * density
    /** La barra superior se dibuja encima del contenido que se desplaza: hay que dejar ese espacio. */
    private val toolbarHeight = resources.getDimensionPixelSize(R.dimen.toolbar_height)

    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB3000000.toInt() }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
        color = ContextCompat.getColor(activity, R.color.primary)
    }
    private val dimPath = Path()
    private val hole = RectF()
    private var hasHole = false
    private var radius = holeRadius

    private val card: View = LayoutInflater.from(activity).inflate(R.layout.view_onboarding_card, this, false)
    private val tvProgress: TextView = card.findViewById(R.id.tvTourProgress)
    private val tvTitle: TextView = card.findViewById(R.id.tvTourTitle)
    private val tvBody: TextView = card.findViewById(R.id.tvTourBody)
    private val btnSkip: MaterialButton = card.findViewById(R.id.btnTourSkip)
    private val btnBack: MaterialButton = card.findViewById(R.id.btnTourBack)
    private val btnNext: MaterialButton = card.findViewById(R.id.btnTourNext)

    private val navigator = TourNavigator(steps.size) { i -> steps[i].target == null || targetOf(i) != null }

    /** Atrás del teléfono: paso anterior; en el primero, cierra el tutorial. */
    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() = goBack()
    }

    /** Si algo se mueve (la lista termina de cargar, se desplaza), el hueco sigue al elemento. */
    private val relayout = ViewTreeObserver.OnGlobalLayoutListener { position() }

    init {
        setWillNotDraw(false)
        elevation = 32 * density
        outlineProvider = null
        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = gap
            marginEnd = gap
        })
        btnNext.setOnClickListener { goNext() }
        btnBack.setOnClickListener { goBack() }
        btnSkip.setOnClickListener { finish() }
    }

    // Se traga todos los toques para que no lleguen a la pantalla de abajo
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = true

    private fun targetOf(i: Int): View? =
        steps[i].target?.invoke()?.takeIf { it.isShown && it.width > 0 && it.height > 0 }

    private fun goNext() {
        if (navigator.next() == null) finish() else render()
    }

    private fun goBack() {
        if (navigator.back() == null) finish() else render()
    }

    private fun render() {
        val i = navigator.current
        val step = steps[i]
        val (position, total) = navigator.progress()
        tvProgress.text = context.getString(R.string.tour_progreso, position, total)
        tvTitle.setText(step.title)
        tvBody.setText(step.body)

        val last = navigator.isLast
        btnNext.setText(if (last) R.string.entendido else R.string.tour_siguiente)
        btnSkip.visibility = if (last) View.INVISIBLE else View.VISIBLE
        btnBack.visibility = if (navigator.isFirst) View.GONE else View.VISIBLE

        targetOf(i)?.let(::scrollIntoView)
        // Después de desplazar, las posiciones ya son las nuevas
        post { position() }
    }

    /**
     * Si el elemento está dentro de algo que se desplaza (el formulario), lo trae a la vista
     * dejando espacio arriba para la barra y abajo para el cuadro. Si no se desplaza, no hace nada.
     */
    private fun scrollIntoView(target: View) {
        val below = (240 * density).toInt()
        target.requestRectangleOnScreen(
            Rect(0, -(toolbarHeight + gap), target.width, target.height + below),
            true
        )
    }

    private fun position() {
        if (navigator.current < 0 || width == 0 || height == 0) return
        val target = targetOf(navigator.current)

        hasHole = target != null
        if (target != null) {
            val me = IntArray(2).also(::getLocationInWindow)
            val there = IntArray(2).also(target::getLocationInWindow)
            val left = (there[0] - me[0]).toFloat()
            val top = (there[1] - me[1]).toFloat()
            hole.set(
                left - holePadding, top - holePadding,
                left + target.width + holePadding, top + target.height + holePadding
            )
            // Botones redondos (casi cuadrados): hueco redondo
            radius = if (abs(target.width - target.height) < 8 * density) min(hole.width(), hole.height()) / 2 else holeRadius
        }

        card.measure(
            MeasureSpec.makeMeasureSpec(width - 2 * gap, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )
        card.translationY = placeTourCard(
            targetTop = if (hasHole) hole.top.toInt() else null,
            targetBottom = if (hasHole) hole.bottom.toInt() else null,
            cardHeight = card.measuredHeight,
            containerHeight = height,
            gap = gap
        ).toFloat()

        // Rectángulo de toda la pantalla menos el hueco (EVEN_ODD = el área repetida queda sin pintar)
        dimPath.reset()
        dimPath.fillType = Path.FillType.EVEN_ODD
        dimPath.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        if (hasHole) dimPath.addRoundRect(hole, radius, radius, Path.Direction.CW)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawPath(dimPath, dimPaint)
        if (hasHole) canvas.drawRoundRect(hole, radius, radius, ringPaint)
    }

    /**
     * Cierra el tutorial desde afuera (ej. la pantalla se destruye mientras está abierto).
     * No llama a [onFinish]: el usuario no lo terminó ni lo saltó, así que no cuenta como visto.
     */
    fun dismiss() {
        val container = parent as? ViewGroup ?: return
        backCallback.remove()
        viewTreeObserver.removeOnGlobalLayoutListener(relayout)
        container.removeView(this)
    }

    /** El usuario llegó al final o lo saltó. */
    private fun finish() {
        if (parent == null) return
        dismiss()
        onFinish()
    }

    companion object {
        /**
         * Abre el tutorial sobre [activity]. Si ningún paso se puede mostrar, termina enseguida.
         * Devuelve null en ese caso.
         */
        fun start(activity: AppCompatActivity, steps: List<TourStep>, onFinish: () -> Unit): TourOverlay? {
            val overlay = TourOverlay(activity, steps, onFinish)
            if (overlay.navigator.start() == null) {
                onFinish()
                return null
            }
            activity.findViewById<ViewGroup>(android.R.id.content).addView(
                overlay,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
            activity.onBackPressedDispatcher.addCallback(activity, overlay.backCallback)
            overlay.viewTreeObserver.addOnGlobalLayoutListener(overlay.relayout)
            overlay.render()
            return overlay
        }
    }
}
