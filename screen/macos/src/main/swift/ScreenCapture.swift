// Потоковый захват основного экрана через ScreenCaptureKit с интерфейсом из C-функций для вызова из JVM.
// Обратных вызовов в JVM нет: она сама забирает последний кадр.

import CoreGraphics
import CoreMedia
import CoreVideo
import Foundation
import ScreenCaptureKit

private let callTimeout: DispatchTimeInterval = .seconds(10)
private let firstFrameTimeout: DispatchTimeInterval = .seconds(3)

private struct CaptureError: Error, CustomStringConvertible {
    let description: String

    init(_ description: String) {
        self.description = description
    }
}

/// Один запущенный поток захвата и его последний кадр.
private final class CaptureSession: NSObject, SCStreamOutput, SCStreamDelegate {

    let width: Int
    let height: Int
    let firstFrame = DispatchSemaphore(value: 0)
    var captureStream: SCStream?

    private let lock = NSLock()
    private var pixels: [UInt32]
    private var sequence: UInt64 = 0
    private var copiedSequence: UInt64 = 0
    private var stopped = false

    init(width: Int, height: Int) {
        self.width = width
        self.height = height
        self.pixels = [UInt32](repeating: 0, count: width * height)
    }

    var hasFrame: Bool {
        lock.lock()
        defer { lock.unlock() }
        return sequence > 0
    }

    func stream(_ stream: SCStream, didOutputSampleBuffer sampleBuffer: CMSampleBuffer, of type: SCStreamOutputType) {
        guard type == .screen, sampleBuffer.isValid,
              let attachments = CMSampleBufferGetSampleAttachmentsArray(sampleBuffer, createIfNecessary: false)
                  as? [[SCStreamFrameInfo: Any]],
              let rawStatus = attachments.first?[.status] as? Int,
              let status = SCFrameStatus(rawValue: rawStatus),
              status == .complete || status == .started,
              let buffer = sampleBuffer.imageBuffer
        else { return }

        store(buffer)
    }

    func stream(_ stream: SCStream, didStopWithError error: Error) {
        NSLog("Screen capture stream stopped: %@", "\(error)")
        lock.lock()
        stopped = true
        lock.unlock()
        firstFrame.signal()
    }

    /// - Returns: 1 - скопирован новый кадр, 0 - нового кадра нет, -1 - поток остановлен или буфер мал
    func copyFrame(into target: UnsafeMutablePointer<UInt32>, capacity: Int) -> Int32 {
        lock.lock()
        defer { lock.unlock() }
        if stopped || capacity < pixels.count { return -1 }
        if sequence == copiedSequence { return 0 }
        pixels.withUnsafeBufferPointer { source in
            if let start = source.baseAddress {
                target.update(from: start, count: source.count)
            }
        }
        copiedSequence = sequence
        return 1
    }

    func stop() {
        guard let active = captureStream else { return }
        let done = DispatchSemaphore(value: 0)
        active.stopCapture(completionHandler: { _ in done.signal() })
        _ = done.wait(timeout: .now() + callTimeout)
        captureStream = nil
    }

    // BGRA в памяти читается как UInt32 0xAARRGGBB: тот же 0xRRGGBB, что ждёт AmbilightEngine
    private func store(_ buffer: CVPixelBuffer) {
        guard CVPixelBufferGetWidth(buffer) == width, CVPixelBufferGetHeight(buffer) == height else { return }
        CVPixelBufferLockBaseAddress(buffer, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(buffer, .readOnly) }
        guard let base = CVPixelBufferGetBaseAddress(buffer) else { return }
        let bytesPerRow = CVPixelBufferGetBytesPerRow(buffer)

        lock.lock()
        // строки буфера могут быть выровнены, поэтому копируются по одной
        pixels.withUnsafeMutableBytes { target in
            guard let start = target.baseAddress else { return }
            for row in 0..<height {
                memcpy(start + row * width * 4, base + row * bytesPerRow, width * 4)
            }
        }
        sequence += 1
        let first = sequence == 1
        lock.unlock()

        if first {
            firstFrame.signal()
        }
    }
}

private let sessionLock = NSLock()
private var session: CaptureSession?

private func currentDisplay() throws -> SCDisplay {
    let done = DispatchSemaphore(value: 0)
    var content: SCShareableContent?
    var failure: Error?
    SCShareableContent.getExcludingDesktopWindows(false, onScreenWindowsOnly: true) { result, error in
        content = result
        failure = error
        done.signal()
    }
    guard done.wait(timeout: .now() + callTimeout) == .success else {
        throw CaptureError("Timeout while reading the display list")
    }
    if let failure = failure { throw failure }

    // монитор 0: основной экран, тот же, что захватывает AWT Robot
    guard let displays = content?.displays,
          let display = displays.first(where: { $0.displayID == CGMainDisplayID() }) ?? displays.first
    else { throw CaptureError("No display found") }
    return display
}

private func startSession(frameWidth: Int, fps: Int) throws -> CaptureSession {
    // первое обращение к CoreGraphics инициализирует его до вызовов ScreenCaptureKit
    _ = CGMainDisplayID()
    if !CGPreflightScreenCaptureAccess() {
        CGRequestScreenCaptureAccess()
        throw CaptureError("No screen recording permission. Allow it for the terminal or IDE and restart it")
    }

    let display = try currentDisplay()
    // уменьшается весь экран, высота по его пропорциям
    let width = max(1, min(frameWidth, display.width))
    let height = max(1, Int((Double(width) * Double(display.height) / Double(display.width)).rounded()))

    let configuration = SCStreamConfiguration()
    configuration.width = width
    configuration.height = height
    configuration.scalesToFit = true
    configuration.pixelFormat = kCVPixelFormatType_32BGRA
    configuration.colorSpaceName = CGColorSpace.sRGB
    configuration.minimumFrameInterval = CMTime(value: 1, timescale: CMTimeScale(max(1, fps)))
    configuration.queueDepth = 3
    configuration.showsCursor = false

    let result = CaptureSession(width: width, height: height)
    let filter = SCContentFilter(display: display, excludingWindows: [])
    let stream = SCStream(filter: filter, configuration: configuration, delegate: result)
    try stream.addStreamOutput(
        result, type: .screen,
        sampleHandlerQueue: DispatchQueue(label: "com.svet.screen-frames", qos: .userInteractive)
    )
    result.captureStream = stream

    let done = DispatchSemaphore(value: 0)
    var failure: Error?
    stream.startCapture(completionHandler: { error in
        failure = error
        done.signal()
    })
    guard done.wait(timeout: .now() + callTimeout) == .success else {
        result.stop()
        throw CaptureError("Timeout while starting the capture")
    }
    if let failure = failure { throw failure }

    // первый кадр нужен, чтобы захват не начинался с чёрного
    _ = result.firstFrame.wait(timeout: .now() + firstFrameTimeout)
    guard result.hasFrame else {
        result.stop()
        throw CaptureError("No frames received from the screen")
    }
    return result
}

/// Запускает захват. Возвращает 0 и размер кадра или -1 и текст ошибки.
@_cdecl("svet_screen_start")
public func svetScreenStart(
    _ frameWidth: Int32,
    _ fps: Int32,
    _ outWidth: UnsafeMutablePointer<Int32>,
    _ outHeight: UnsafeMutablePointer<Int32>,
    _ errorText: UnsafeMutablePointer<CChar>,
    _ errorCapacity: Int32
) -> Int32 {
    sessionLock.lock()
    defer { sessionLock.unlock() }
    do {
        if session != nil { throw CaptureError("Screen capture is already running") }
        let started = try startSession(frameWidth: Int(frameWidth), fps: Int(fps))
        session = started
        outWidth.pointee = Int32(started.width)
        outHeight.pointee = Int32(started.height)
        return 0
    } catch {
        _ = "\(error)".withCString { strlcpy(errorText, $0, Int(errorCapacity)) }
        return -1
    }
}

/// Копирует последний кадр: 1 - новый кадр, 0 - нового нет, -1 - захват остановлен или буфер мал.
@_cdecl("svet_screen_copy_frame")
public func svetScreenCopyFrame(_ target: UnsafeMutablePointer<UInt32>, _ capacity: Int32) -> Int32 {
    sessionLock.lock()
    let current = session
    sessionLock.unlock()
    return current?.copyFrame(into: target, capacity: Int(capacity)) ?? -1
}

/// Останавливает захват, повторный вызов безопасен.
@_cdecl("svet_screen_stop")
public func svetScreenStop() {
    sessionLock.lock()
    defer { sessionLock.unlock() }
    session?.stop()
    session = nil
}
