package com.sobuz.livetv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sobuz.livetv.data.Aspect
import com.sobuz.livetv.data.Category
import com.sobuz.livetv.data.Channel
import com.sobuz.livetv.data.Quality

/** Tiny in-app language switch (English / বাংলা) — changes instantly, no restart. */
object I18n {
    var bangla by mutableStateOf(false)
    fun tr(en: String, bn: String): String = if (bangla) bn else en
}

fun tr(en: String, bn: String) = I18n.tr(en, bn)

val Category.title: String get() = tr(label, bn)
val Quality.title: String get() = tr(label, bn)
val Aspect.title: String get() = tr(label, bn)

fun Channel.categoryText(): String =
    categories.filter { it != Category.ALL && !it.special }.joinToString(" · ") { it.title }
