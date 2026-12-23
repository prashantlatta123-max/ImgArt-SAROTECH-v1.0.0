package com.sarotech.imgart.ui

enum class ImgArtTool(val title: String) {
    LENS("Lens/Bokeh"),
    ENHANCE("Enhance"),
    FILTERS("Filters"),
    TUNE("Tune Image"),
    TONAL("Tonal Contrast"),
    CURVES("Curves"),
    COLOR("Color"),
    GRADE("Color Grade"),
    SELECTIVE("Selective"),
    PERSPECTIVE("Perspective"),
    DENOISE("Denoise"),
    BLOOM("Bloom")
}

enum class BokehShape(val id: Int) {
    ROUND(0),
    HEX(1),
    ZEISS_SWIRL(2)
}

enum class ExportFormat(val mime: String, val ext: String) {
    JPG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    DNG("image/x-adobe-dng", "dng")
}

object ImgArtMeta {
    const val APP_NAME = "ImgArt"
    const val BRAND = "SAROTECH"
    const val DEVELOPER = "Prashant Latta"
    const val REPO_URL = "https://github.com/prashantlatta123-max"
}
