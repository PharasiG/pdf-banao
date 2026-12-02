package io.github.zav.pdfbanao.core.pdf

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Tells Hilt which classes do the PDF work. */
@Module
@InstallIn(SingletonComponent::class)
internal interface PdfModule {
    @Binds
    fun pdfCreator(creator: PdfBoxCreator): PdfCreator

    @Binds
    fun pdfSizeEstimator(estimator: SamplePagesEstimator): PdfSizeEstimator

    @Binds
    fun pdfRenderer(renderer: AndroidPdfRendererService): PdfRendererService

    @Binds
    fun pdfJoiner(joiner: PdfBoxJoiner): PdfJoiner

    @Binds
    fun pdfSplitter(splitter: PdfBoxSplitter): PdfSplitter

    @Binds
    fun pdfArranger(arranger: PdfBoxArranger): PdfArranger

    @Binds
    fun pdfStamper(stamper: PdfBoxStamper): PdfStamper

    @Binds
    fun pdfShrinker(shrinker: PdfBoxShrinker): PdfShrinker

    @Binds
    fun pdfLocker(locker: PdfBoxLocker): PdfLocker

    @Binds
    fun pdfPhotoMaker(maker: RendererPdfPhotoMaker): PdfPhotoMaker
}
