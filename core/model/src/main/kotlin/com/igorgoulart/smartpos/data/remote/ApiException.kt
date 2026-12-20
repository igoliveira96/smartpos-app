package com.igorgoulart.smartpos.data.remote

import java.io.IOException

class ApiException(val status: Int, val code: String? = null) : IOException("HTTP $status")
