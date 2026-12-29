package nl.timvanbergen.notities.ui

private fun rond(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${r * 2} 0a$r $r 0 1 0 ${-r * 2} 0z"

/** Lijn-iconen (24×24) als SVG-paden, dezelfde als op de website; ook het glazen menu kan hiermee overweg. */
object Iconen {
    const val gear = "M4 7h9M17 7h3M4 17h3M11 17h9M15 4.500a2.500 2.500 0 1 1 0 5a2.500 2.500 0 0 1 0-5zM9 14.500a2.500 2.500 0 1 1 0 5a2.500 2.500 0 0 1 0-5z"
    val list = "M9 6h11M9 12h11M9 18h11" + rond(4.5f, 6f, 1.2f) + rond(4.5f, 12f, 1.2f) + rond(4.5f, 18f, 1.2f)
    val more = rond(5.5f, 12f, 1.6f) + rond(12f, 12f, 1.6f) + rond(18.5f, 12f, 1.6f)
    val eye = "M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z" + rond(12f, 12f, 3f)
    const val down = "M6 9l6 6 6-6"
    const val hourglass = "M6 2h12M6 22h12M7 2v4a5 5 0 0 0 5 5 5 5 0 0 0 5-5V2M7 22v-4a5 5 0 0 1 5-5 5 5 0 0 1 5 5v4"
    const val note = "M7 3h7l5 5v11a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM14 3v5h5M8.5 13h7M8.5 17h5"
    const val bell = "M6 16v-5a6 6 0 0 1 12 0v5l1.5 2h-15zM10 20.5a2 2 0 0 0 4 0"
    const val plus = "M12 5v14M5 12h14"
    const val search = "M10.5 4a6.5 6.5 0 1 1 0 13a6.5 6.5 0 0 1 0-13zM15.5 15.5 20 20"
    const val pin = "M9 4h6l-1 6 3 3v2H7v-2l3-3-1-6zM12 15v5"
    const val tag = "M3.5 12.5V5A1.5 1.5 0 0 1 5 3.5h7.5l8 8-9 9zM8 8h.01"
    const val palette = "M12 3.5a8.5 8.5 0 0 0 0 17c1.4 0 2-1 1.6-2.1-.5-1.3.4-2.4 1.8-2.4H17a3.5 3.5 0 0 0 3.5-3.5c0-5-3.8-9-8.5-9zM7.5 11h.01M10 7.5h.01M14.5 7.5h.01"
    const val archive = "M3.5 4.5h17v4h-17zM5 8.5v10A1.5 1.5 0 0 0 6.5 20h11a1.5 1.5 0 0 0 1.5-1.5v-10M10 12.5h4"
    const val trash = "M4 7h16M10 11v6M14 11v6M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-12M9 7V4h6v3"
    const val copy = "M10 8h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-8a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2zM16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2"
    const val share = "M12 4v11M8 8l4-4 4 4M5 13v5a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-5"
    const val history = "M4 12a8 8 0 1 0 2.3-5.6M4 4v4h4M12 8v4l3 2"
    const val pencil = "M4 20h4L19 9l-4-4L4 16v4zM13.5 6.5l4 4"
    const val check = "M4.5 12.8 9.8 18.5 19.5 5.5"
    const val grid = "M4 5.200A1.200 1.200 0 0 1 5.200 4h3.600A1.200 1.200 0 0 1 10 5.200v3.600A1.200 1.200 0 0 1 8.800 10H5.200A1.200 1.200 0 0 1 4 8.800zM14 5.200A1.200 1.200 0 0 1 15.200 4h3.600A1.200 1.200 0 0 1 20 5.200v3.600a1.200 1.200 0 0 1-1.200 1.200h-3.600A1.200 1.200 0 0 1 14 8.800zM4 15.200A1.200 1.200 0 0 1 5.200 14h3.600a1.200 1.200 0 0 1 1.200 1.200v3.600A1.200 1.200 0 0 1 8.800 20H5.200A1.200 1.200 0 0 1 4 18.800zM14 15.200a1.200 1.200 0 0 1 1.200-1.200h3.600a1.200 1.200 0 0 1 1.200 1.200v3.600a1.200 1.200 0 0 1-1.200 1.200h-3.600a1.200 1.200 0 0 1-1.200-1.200z"
    const val rows = "M4 5h16M4 12h16M4 19h16"
    const val sort = "M7 4v16M3 16l4 4 4-4M17 20V4M13 8l4-4 4 4"
    const val download = "M12 4v11M8 11l4 4 4-4M5 19h14"
    const val calendar = "M5 5h14a1.5 1.5 0 0 1 1.5 1.5V19a1.5 1.5 0 0 1-1.5 1.5H5A1.5 1.5 0 0 1 3.5 19V6.5A1.5 1.5 0 0 1 5 5zM3.5 10h17M8 3v4M16 3v4"
    const val person = "M12 4.5a3.5 3.5 0 1 1 0 7a3.5 3.5 0 0 1 0-7zM5 20c1-4 4-5.5 7-5.5s6 1.5 7 5.5"
    const val keyboard = "M3 6h18v12H3zM7 10h.01M11 10h.01M15 10h.01M7 14h10"
    const val back = "M15 5l-7 7 7 7"
    const val left = back
    const val right = "M9 5l7 7-7 7"
    const val next = "M9 5l7 7-7 7"
    const val close = "M6 6l12 12M18 6 6 18"
    const val bold = "M7 5h6a3.5 3.5 0 0 1 0 7H7zM7 12h7a3.5 3.5 0 0 1 0 7H7z"
    const val italic = "M10 5h8M6 19h8M14 5l-4 14"
    const val heading = "M6 5v14M18 5v14M6 12h12"
    const val bullet = "M10 6h10M10 12h10M10 18h10M5 6h.01M5 12h.01M5 18h.01"
    const val checkbox = "M5 4h14a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM8 12l3 3 5-6"
    const val link = "M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1"
    const val quote = "M5 7h5v5H6.5L5 17M14 7h5v5h-3.5L14 17"
    const val code = "M8 7l-5 5 5 5M16 7l5 5-5 5M14 4l-4 16"
    const val pdf = "M7 3h7l5 5v11a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM14 3v5h5M9 13h1.5a1.5 1.5 0 0 1 0 3H9v-3zM9 16v2M14 13v5M14 13h2M14 15.5h1.5"
    const val sync = "M20 11a8 8 0 0 0-14.3-4.3L4 9M4 4v5h5M4 13a8 8 0 0 0 14.3 4.3L20 15M20 20v-5h-5"
}
