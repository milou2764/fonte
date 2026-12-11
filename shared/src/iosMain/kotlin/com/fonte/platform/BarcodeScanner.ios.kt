package com.fonte.platform

import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.useContents
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureMetadataOutput
import platform.AVFoundation.AVCaptureMetadataOutputObjectsDelegateProtocol
import platform.AVFoundation.AVCaptureOutput
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMetadataMachineReadableCodeObject
import platform.AVFoundation.AVMetadataObjectTypeEAN13Code
import platform.AVFoundation.AVMetadataObjectTypeEAN8Code
import platform.AVFoundation.AVMetadataObjectTypeUPCECode
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.CoreGraphics.CGRect
import platform.Foundation.NSSelectorFromString
import platform.UIKit.UIButton
import platform.UIKit.UIButtonTypeSystem
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIControlStateNormal
import platform.UIKit.UIFont
import platform.UIKit.UILabel
import platform.UIKit.UIModalPresentationFullScreen
import platform.UIKit.UIViewController
import platform.UIKit.NSTextAlignmentCenter
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_get_global_queue
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT

/**
 * Lecture d'un code-barres avec la caméra, par AVFoundation : une vue plein écran,
 * la détection des codes EAN-13, EAN-8 et UPC-E, un bouton pour annuler. Le premier
 * code lu ferme la vue et remonte sa valeur.
 */
@OptIn(ExperimentalForeignApi::class)
actual fun scanBarcode(onResult: (String) -> Unit, onError: (String) -> Unit) {
    if (AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo) == null) {
        onError("Aucune caméra sur cet appareil : cherche l'aliment par son nom.")
        return
    }
    fun present() {
        val host = topViewController() ?: run { onError("Impossible d'ouvrir la caméra."); return }
        val scanner = BarcodeScannerViewController(onResult, onError)
        scanner.modalPresentationStyle = UIModalPresentationFullScreen
        host.presentViewController(scanner, animated = true, completion = null)
    }
    when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
        AVAuthorizationStatusAuthorized -> present()
        AVAuthorizationStatusNotDetermined -> AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
            dispatch_async(dispatch_get_main_queue()) {
                if (granted) present() else onError("Accès à la caméra refusé : autorise Fonte dans Réglages pour scanner.")
            }
        }
        else -> onError("Accès à la caméra refusé : autorise Fonte dans Réglages pour scanner.")
    }
}

@OptIn(ExperimentalForeignApi::class)
private class BarcodeScannerViewController(
    private val onResult: (String) -> Unit,
    private val onError: (String) -> Unit
) : UIViewController(nibName = null, bundle = null) {

    private val session = AVCaptureSession()
    private var previewLayer: AVCaptureVideoPreviewLayer? = null
    private var done = false
    private val delegate = MetadataDelegate { code -> finish(code) }

    override fun viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor.blackColor

        val device = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo)
        val input = device?.let { AVCaptureDeviceInput.deviceInputWithDevice(it, error = null) }
        if (input == null || !session.canAddInput(input)) {
            fail("La caméra n'a pas pu démarrer.")
            return
        }
        session.addInput(input)

        val output = AVCaptureMetadataOutput()
        if (!session.canAddOutput(output)) {
            fail("La caméra ne sait pas lire les codes-barres.")
            return
        }
        session.addOutput(output)
        output.setMetadataObjectsDelegate(delegate, queue = dispatch_get_main_queue())
        output.metadataObjectTypes = listOf(AVMetadataObjectTypeEAN13Code, AVMetadataObjectTypeEAN8Code, AVMetadataObjectTypeUPCECode)

        val layer = AVCaptureVideoPreviewLayer(session = session)
        layer.videoGravity = AVLayerVideoGravityResizeAspectFill
        layer.frame = view.bounds
        view.layer.addSublayer(layer)
        previewLayer = layer

        val hint = UILabel().apply {
            text = "Vise le code-barres du produit"
            textColor = UIColor.whiteColor
            textAlignment = NSTextAlignmentCenter
            font = UIFont.systemFontOfSize(17.0)
        }
        view.addSubview(hint)
        hint.setFrame(view.bounds.useContents { CGRectMakeSafe(0.0, size.height - 160.0, size.width, 30.0) })

        val cancel = UIButton.buttonWithType(UIButtonTypeSystem)
        cancel.setTitle("Annuler", forState = UIControlStateNormal)
        cancel.setTitleColor(UIColor.whiteColor, forState = UIControlStateNormal)
        cancel.titleLabel?.font = UIFont.boldSystemFontOfSize(18.0)
        cancel.addTarget(this, NSSelectorFromString("cancelTapped"), UIControlEventTouchUpInside)
        view.addSubview(cancel)
        cancel.setFrame(view.bounds.useContents { CGRectMakeSafe(0.0, size.height - 110.0, size.width, 44.0) })

        dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) {
            session.startRunning()
        }
    }

    override fun viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        previewLayer?.frame = view.bounds
    }

    @ObjCAction
    fun cancelTapped() {
        if (done) return
        done = true
        stop()
        dismissViewControllerAnimated(true, completion = null)
    }

    private fun finish(code: String) {
        if (done) return
        done = true
        stop()
        dismissViewControllerAnimated(true) { onResult(code) }
    }

    private fun fail(message: String) {
        if (done) return
        done = true
        dismissViewControllerAnimated(true) { onError(message) }
    }

    private fun stop() {
        if (session.running) session.stopRunning()
    }
}

/** Reçoit les codes détectés ; ne garde que le premier lisible. */
private class MetadataDelegate(private val onCode: (String) -> Unit) :
    NSObject(), AVCaptureMetadataOutputObjectsDelegateProtocol {
    override fun captureOutput(
        output: AVCaptureOutput,
        didOutputMetadataObjects: List<*>,
        fromConnection: AVCaptureConnection
    ) {
        val code = didOutputMetadataObjects
            .filterIsInstance<AVMetadataMachineReadableCodeObject>()
            .firstNotNullOfOrNull { it.stringValue }
        if (code != null) onCode(code)
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun CGRectMakeSafe(x: Double, y: Double, w: Double, h: Double): CValue<CGRect> =
    platform.CoreGraphics.CGRectMake(x, y, w, h)
