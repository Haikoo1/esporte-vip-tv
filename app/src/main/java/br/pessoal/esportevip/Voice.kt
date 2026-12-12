package br.pessoal.esportevip

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent

/**
 * Ditado pelo reconhecedor do próprio sistema, acionado pelo usuário.
 * A Amazon informa que o Fire TV não oferece esse reconhecedor; por isso a opção
 * só aparece se o aparelho disser que tem um. O app não usa o microfone.
 */
object Voice {
    fun intent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")

    fun available(context: Context) = intent().resolveActivity(context.packageManager) != null
}
