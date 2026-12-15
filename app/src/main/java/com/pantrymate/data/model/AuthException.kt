package com.pantrymate.data.model

sealed class AuthException(message: String) : Exception(message) {
    data object InvalidEmail : AuthException("")
    data object InvalidCredentials : AuthException("")
    data object EmailAlreadyInUse : AuthException("")
    data object WeakPassword : AuthException("")
    data object NetworkError : AuthException("")
    data object TooManyRequests : AuthException("")
    data object UserDisabled : AuthException("")
    data object Unknown : AuthException("")
}

fun AuthException.toUserMessage(): String {
    return when (this) {
        AuthException.InvalidEmail ->
            "Địa chỉ email không hợp lệ"

        AuthException.InvalidCredentials ->
            "Email hoặc mật khẩu không chính xác"

        AuthException.EmailAlreadyInUse ->
            "Email này đã được sử dụng"

        AuthException.WeakPassword ->
            "Mật khẩu quá yếu. Vui lòng sử dụng ít nhất 6 ký tự"

        AuthException.NetworkError ->
            "Không thể kết nối mạng. Vui lòng thử lại"

        AuthException.TooManyRequests ->
            "Bạn đã thử quá nhiều lần. Vui lòng thử lại sau"

        AuthException.UserDisabled ->
            "Tài khoản này đã bị vô hiệu hóa"

        AuthException.Unknown ->
            "Đã xảy ra lỗi không xác định. Vui lòng thử lại"
    }
}