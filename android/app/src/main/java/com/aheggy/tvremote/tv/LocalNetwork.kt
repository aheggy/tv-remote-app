package com.aheggy.tvremote.tv

// Home-network IPv4 addresses: 10.x.x.x, 172.16-31.x.x, 192.168.x.x.
// We only ever talk to these, and only accept self-signed TV certificates for these.
private val LOCAL_IP = Regex("""^(10\.\d{1,3}|192\.168|172\.(1[6-9]|2\d|3[01]))\.\d{1,3}\.\d{1,3}$""")

fun isLocalIp(ip: String): Boolean =
    LOCAL_IP.matches(ip) && ip.split(".").all { it.toInt() in 0..255 }
