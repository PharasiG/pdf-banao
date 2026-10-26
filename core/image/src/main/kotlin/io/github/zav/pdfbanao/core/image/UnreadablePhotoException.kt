package io.github.zav.pdfbanao.core.image

import java.io.IOException

/** The file opened, but it is not a photo this phone can read, or the photo is damaged. */
class UnreadablePhotoException(
    message: String,
) : IOException(message)
