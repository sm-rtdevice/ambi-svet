// Прототип потокового захвата экрана через ScreenCaptureKit (этап 2 плана нативного захвата).
// Запуск: capture-prototype [fps] [ширина кадра] [секунды], по умолчанию 30 384 30.

import CoreGraphics
import CoreImage
import CoreMedia
import CoreVideo
import Foundation
import ScreenCaptureKit

/// Показатели за промежуток времени.
struct Stats {
    var frames = 0
    var idle = 0
    var ageSum = 0.0
    var ageMax = 0.0
    var gapMax = 0.0
    var copySum = 0.0
}

let timebase: mach_timebase_info_data_t = {
    var info = mach_timebase_info_data_t()
    mach_timebase_info(&info)
    return info
}()

/// Разница двух отметок mach_absolute_time в миллисекундах.
func milliseconds(from: UInt64, to: UInt64) -> Double {
    let ticks = to >= from ? Double(to - from) : -Double(from - to)
    return ticks * Double(timebase.numer) / Double(timebase.denom) / 1_000_000
}

/// Процессорное время процесса (user + system), секунды.
func processCpuSeconds() -> Double {
    var usage = rusage()
    getrusage(RUSAGE_SELF, &usage)
    let user = Double(usage.ru_utime.tv_sec) + Double(usage.ru_utime.tv_usec) / 1_000_000
    let system = Double(usage.ru_stime.tv_sec) + Double(usage.ru_stime.tv_usec) / 1_000_000
    return user + system
}

/// Принимает кадры потока и копирует последний в заранее выделенный буфер, как это будет делать библиотека.
final class Collector: NSObject, SCStreamOutput, SCStreamDelegate {

    private let width: Int
    private let height: Int
    private let lock = NSLock()
    private var pixels: [UInt32]
    private var stats = Stats()
    private var lastFrameTime: UInt64 = 0
    private var lastBuffer: CVPixelBuffer?

    init(width: Int, height: Int) {
        self.width = width
        self.height = height
        self.pixels = [UInt32](repeating: 0, count: width * height)
    }

    func stream(_ stream: SCStream, didOutputSampleBuffer sampleBuffer: CMSampleBuffer, of type: SCStreamOutputType) {
        guard type == .screen, sampleBuffer.isValid,
              let attachments = CMSampleBufferGetSampleAttachmentsArray(sampleBuffer, createIfNecessary: false)
                  as? [[SCStreamFrameInfo: Any]],
              let info = attachments.first,
              let rawStatus = info[.status] as? Int,
              let status = SCFrameStatus(rawValue: rawStatus)
        else { return }

        let received = mach_absolute_time()
        guard status == .complete, let buffer = sampleBuffer.imageBuffer else {
            if status == .idle {
                lock.lock()
                stats.idle += 1
                lock.unlock()
            }
            return
        }

        lock.lock()
        defer { lock.unlock() }

        copy(buffer)
        lastBuffer = buffer
        stats.copySum += milliseconds(from: received, to: mach_absolute_time())
        stats.frames += 1

        if let displayTime = info[.displayTime] as? UInt64 {
            let age = milliseconds(from: displayTime, to: received)
            stats.ageSum += age
            stats.ageMax = max(stats.ageMax, age)
        }
        if lastFrameTime != 0 {
            stats.gapMax = max(stats.gapMax, milliseconds(from: lastFrameTime, to: received))
        }
        lastFrameTime = received
    }

    func stream(_ stream: SCStream, didStopWithError error: Error) {
        print("Stream stopped: \(error)")
        exit(1)
    }

    /// Возвращает показатели с прошлого вызова и обнуляет их.
    func takeStats() -> Stats {
        lock.lock()
        defer { lock.unlock() }
        let result = stats
        stats = Stats()
        return result
    }

    /// Сохраняет последний кадр в PNG: проверить, что виден весь экран и цвета верные.
    func savePng(to url: URL) throws -> Bool {
        lock.lock()
        defer { lock.unlock() }
        guard let buffer = lastBuffer,
              let colorSpace = CGColorSpace(name: CGColorSpace.sRGB)
        else { return false }
        try CIContext().writePNGRepresentation(
            of: CIImage(cvPixelBuffer: buffer), to: url, format: .BGRA8, colorSpace: colorSpace
        )
        return true
    }

    // BGRA в памяти читается как UInt32 0xAARRGGBB: это тот же 0xRRGGBB, что ждёт AmbilightEngine
    private func copy(_ buffer: CVPixelBuffer) {
        guard CVPixelBufferGetWidth(buffer) == width, CVPixelBufferGetHeight(buffer) == height else { return }
        CVPixelBufferLockBaseAddress(buffer, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(buffer, .readOnly) }
        guard let base = CVPixelBufferGetBaseAddress(buffer) else { return }

        // строки буфера могут быть выровнены, поэтому копируются по одной
        let bytesPerRow = CVPixelBufferGetBytesPerRow(buffer)
        pixels.withUnsafeMutableBytes { target in
            guard let start = target.baseAddress else { return }
            for row in 0..<height {
                memcpy(start + row * width * 4, base + row * bytesPerRow, width * 4)
            }
        }
    }
}

func argument(_ index: Int, _ fallback: Int) -> Int {
    guard CommandLine.arguments.count > index, let value = Int(CommandLine.arguments[index]), value > 0
    else { return fallback }
    return value
}

let fps = argument(1, 30)
let frameWidth = argument(2, 384)
let seconds = argument(3, 30)

if !CGPreflightScreenCaptureAccess() {
    CGRequestScreenCaptureAccess()
    print("Нет разрешения на запись экрана. Выдайте его терминалу или IDE в настройках")
    print("конфиденциальности (запись экрана), перезапустите это приложение и программу.")
    exit(1)
}

do {
    let content = try await SCShareableContent.excludingDesktopWindows(false, onScreenWindowsOnly: true)
    // монитор 0: основной экран, тот же, что захватывает AWT Robot
    guard let display = content.displays.first(where: { $0.displayID == CGMainDisplayID() })
        ?? content.displays.first
    else {
        print("Экран не найден")
        exit(1)
    }

    // уменьшается весь экран, высота по его пропорциям
    let frameHeight = max(1, Int((Double(frameWidth) * Double(display.height) / Double(display.width)).rounded()))

    let configuration = SCStreamConfiguration()
    configuration.width = frameWidth
    configuration.height = frameHeight
    configuration.scalesToFit = true
    configuration.pixelFormat = kCVPixelFormatType_32BGRA
    configuration.colorSpaceName = CGColorSpace.sRGB
    configuration.minimumFrameInterval = CMTime(value: 1, timescale: CMTimeScale(fps))
    configuration.queueDepth = 3
    configuration.showsCursor = false

    let filter = SCContentFilter(display: display, excludingWindows: [])
    let collector = Collector(width: frameWidth, height: frameHeight)
    let stream = SCStream(filter: filter, configuration: configuration, delegate: collector)
    try stream.addStreamOutput(
        collector, type: .screen,
        sampleHandlerQueue: DispatchQueue(label: "screen-frames", qos: .userInteractive)
    )
    try await stream.startCapture()
    print("Screen \(display.width)x\(display.height), frame \(frameWidth)x\(frameHeight), target \(fps) fps, \(seconds) s")

    var total = Stats()
    var measuredSeconds = 0.0
    var measuredCpu = 0.0
    var previousTime = mach_absolute_time()
    var previousCpu = processCpuSeconds()

    for second in 1...seconds {
        try await Task.sleep(nanoseconds: 1_000_000_000)

        let stats = collector.takeStats()
        let now = mach_absolute_time()
        let cpu = processCpuSeconds()
        let elapsed = milliseconds(from: previousTime, to: now) / 1000
        let cpuUsed = cpu - previousCpu
        previousTime = now
        previousCpu = cpu

        let count = Double(max(stats.frames, 1))
        print(String(
            format: "%3d | fps %5.1f | idle %3d | age avg %5.1f max %5.1f ms | gap max %6.1f ms | copy %.3f ms | cpu %4.1f%%",
            second, Double(stats.frames) / elapsed, stats.idle,
            stats.ageSum / count, stats.ageMax, stats.gapMax, stats.copySum / count, cpuUsed / elapsed * 100
        ))

        // первая секунда - запуск потока, в итог не входит
        if second > 1 {
            total.frames += stats.frames
            total.ageSum += stats.ageSum
            total.ageMax = max(total.ageMax, stats.ageMax)
            total.gapMax = max(total.gapMax, stats.gapMax)
            total.copySum += stats.copySum
            measuredSeconds += elapsed
            measuredCpu += cpuUsed
        }
    }

    try await stream.stopCapture()

    if measuredSeconds > 0 {
        let count = Double(max(total.frames, 1))
        print(String(
            format: "TOTAL | fps %.1f | age avg %.1f max %.1f ms | gap max %.1f ms | copy %.3f ms | cpu %.1f%%",
            Double(total.frames) / measuredSeconds, total.ageSum / count, total.ageMax, total.gapMax,
            total.copySum / count, measuredCpu / measuredSeconds * 100
        ))
    }

    let png = URL(fileURLWithPath: "frame.png")
    if try collector.savePng(to: png) {
        print("Last frame saved to \(png.path)")
    } else {
        print("No frames received")
    }
} catch {
    print("Capture failed: \(error)")
    exit(1)
}
