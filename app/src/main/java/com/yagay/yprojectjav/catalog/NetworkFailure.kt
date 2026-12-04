package com.yagay.yprojectjav.catalog

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

internal enum class FailureKind {
    OFFLINE, TIMEOUT, SECURITY, RESTRICTED, RATE_LIMIT, NOT_FOUND, UNAVAILABLE, INVALID_RESPONSE, OTHER
}
internal class HttpFailure(val status: Int) : IOException("HTTP " + status)
internal class ResponseFailure(val kind: FailureKind) : IOException(kind.name)
internal data class NetworkFailure(val kind: FailureKind, val message: String)

internal fun networkFailure(error: Throwable): NetworkFailure {
    val kind = when (error) {
        is ResponseFailure -> error.kind
        is HttpFailure -> when (error.status) {
            401, 403 -> FailureKind.RESTRICTED
            429 -> FailureKind.RATE_LIMIT
            404, 410 -> FailureKind.NOT_FOUND
            in 500..599 -> FailureKind.UNAVAILABLE
            else -> FailureKind.OTHER
        }
        is SSLException -> FailureKind.SECURITY
        is SocketTimeoutException -> FailureKind.TIMEOUT
        is UnknownHostException, is ConnectException -> FailureKind.OFFLINE
        is IOException -> FailureKind.UNAVAILABLE
        else -> FailureKind.OTHER
    }
    val message = when (kind) {
        FailureKind.OFFLINE -> "网络连接或域名解析失败，请检查连接后重试。"
        FailureKind.TIMEOUT -> "请求超时，请稍后重试。"
        FailureKind.SECURITY -> "连接安全检查未通过，已停止请求。"
        FailureKind.RESTRICTED -> "服务拒绝访问，请检查服务的访问条件。"
        FailureKind.RATE_LIMIT -> "请求过于频繁，请等待服务允许后再重试。"
        FailureKind.NOT_FOUND -> "页面不存在或已移除。"
        FailureKind.UNAVAILABLE -> "服务暂时不可用，请稍后重试。"
        FailureKind.INVALID_RESPONSE -> "服务返回了无法处理的响应。"
        FailureKind.OTHER -> "加载失败，请稍后重试。"
    }
    return NetworkFailure(kind, message)
}
