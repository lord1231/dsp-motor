package com.ornek.dsp

import android.content.res.Configuration
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*

/** Çizilen ekranı düzenler: dB yazılarını hizalar, yatayda menüyü sola alır. */
object EqLayout {
    fun attach(root: LinearLayout) {
        root.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View?, child: View?) {
                // StudioUi önce sayfayı, sonra menüyü ekler
                if (root.childCount == 2 && root.orientation == LinearLayout.VERTICAL) {
                    root.post { arrange(root) }
                }
            }
            override fun onChildViewRemoved(parent: View?, child: View?) {}
        })
    }

    private fun arrange(root: LinearLayout) {
        if (root.childCount != 2 || root.orientation != LinearLayout.VERTICAL) return
        val scroll = root.getChildAt(0) as? ScrollView ?: return
        val page = scroll.getChildAt(0) as? LinearLayout ?: return
        val nav = root.getChildAt(1) as? LinearLayout ?: return
        val d = root.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val wide = root.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        // EQ paneli: içinde yana kayan bant listesi olan kart
        var panel: LinearLayout? = null
        var scale: LinearLayout? = null
        for (i in 0 until page.childCount) {
            val card = page.getChildAt(i) as? LinearLayout ?: continue
            for (j in 0 until card.childCount) {
                val row = card.getChildAt(j) as? LinearLayout ?: continue
                if (row.childCount == 2 && row.getChildAt(1) is HorizontalScrollView) {
                    panel = card
                    scale = row
                }
            }
        }

        if (wide) {
            root.orientation = LinearLayout.HORIZONTAL
            root.removeView(nav)
            nav.orientation = LinearLayout.VERTICAL
            for (i in 0 until nav.childCount) {
                nav.getChildAt(i).layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
                    .apply { setMargins(dp(4), dp(3), dp(4), dp(3)) }
                (nav.getChildAt(i) as? TextView)?.setPadding(0, 0, 0, 0)
            }
            root.addView(nav, 0, LinearLayout.LayoutParams(dp(92), -1))
            scroll.layoutParams = LinearLayout.LayoutParams(0, -1, 1f)
        }

        val eq = panel ?: return
        val row = scale ?: return
        var fader = dp(154)
        if (wide) {
            // Başlık, bağlantılar ve alt açıklama gizlenir; sürgülere yer açılır
            for (i in 0 until minOf(3, page.childCount)) page.getChildAt(i).visibility = View.GONE
            eq.getChildAt(1).visibility = View.GONE
            val heading = eq.getChildAt(0) as LinearLayout
            val actions = eq.getChildAt(eq.childCount - 1)
            eq.removeView(actions)
            heading.addView(actions, LinearLayout.LayoutParams(dp(250), -2))
            fader = maxOf(fader, root.height - dp(170))
        }

        val strips = (row.getChildAt(1) as HorizontalScrollView).getChildAt(0) as LinearLayout
        for (i in 0 until strips.childCount) {
            val control = (strips.getChildAt(i) as LinearLayout).getChildAt(1)
            control.layoutParams = control.layoutParams.apply { height = fader }
        }

        // Yazılar sürgü üzerindeki gerçek konumlarına yerleştirilir
        val old = row.getChildAt(0) as? TextView ?: return
        val labels = FrameLayout(root.context)
        listOf("+12", "+6", "0", "-6", "-12").forEachIndexed { i, name ->
            val label = TextView(root.context).apply {
                text = name
                textSize = 10f
                gravity = Gravity.CENTER
                setTextColor(old.currentTextColor)
            }
            labels.addView(label, FrameLayout.LayoutParams(-1, dp(16))
                .apply { topMargin = dp(37) + (fader - dp(16)) * i / 4 - dp(8) })
        }
        row.removeViewAt(0)
        row.addView(labels, 0, LinearLayout.LayoutParams(dp(34), dp(37) + fader))
    }
}
