package com.quizai.data

import java.io.EOFException
import java.net.SocketException
import java.net.UnknownHostException

/** A reply arrived with a failing status. Never retried. */
internal class HttpStatusException(val status: Int) : Exception(
    if (status == 429) "تعداد درخواست‌ها زیاد است؛ کمی بعد دوباره بزن."
    else "سرویس تحلیل نتوانست سؤال را پردازش کند."
)

/** Connection refused or reset, DNS failure, or a dropped stream. Timeouts and TLS errors are not retried. */
internal fun isTransient(error: Throwable): Boolean =
    error is SocketException || error is UnknownHostException || error is EOFException
