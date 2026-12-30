import XCTest
import AVFoundation
@testable import JW_Video_Downloader

final class Mp3LocalTests:XCTestCase {
    func testOutputFormats() {
        XCTAssertEqual(DownloadFormat.outputs("test.mp4",format:0,bitrate:128),["test.mp4"])
        XCTAssertEqual(DownloadFormat.outputs("test.mp4",format:1,bitrate:96),["test-96k.mp3"])
        XCTAssertEqual(DownloadFormat.outputs("test.mp4",format:2,bitrate:192),["test.mp4","test-192k.mp3"])
        XCTAssertFalse(DownloadFormat.audioName("../a/b.mp4",bitrate:128).contains("/"))
    }

    func fixture(_ name:String,_ ext:String) throws -> URL {
        try XCTUnwrap(Bundle(for:type(of:self)).url(forResource:name,withExtension:ext))
    }
    func verify(_ data:Data,channels:AVAudioChannelCount) throws {
        let path=FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString+".mp3")
        defer{try? FileManager.default.removeItem(at:path)}
        try data.write(to:path)
        let f=try AVAudioFile(forReading:path)
        XCTAssertEqual(f.processingFormat.channelCount,channels)
        XCTAssertEqual(Double(f.length)/f.processingFormat.sampleRate,2,accuracy:0.2)
        let b=try XCTUnwrap(AVAudioPCMBuffer(pcmFormat:f.processingFormat,frameCapacity:4096))
        try f.read(into:b);XCTAssertGreaterThan(b.frameLength,0)
    }
    func testMono96() async throws {try await checkMono(96)}
    func testMono128() async throws {try await checkMono(128)}
    func testMono192() async throws {try await checkMono(192)}
    func checkMono(_ bitrate:Int) async throws {
        let u=try fixture("mono","mp4");let before=try Data(contentsOf:u)
        let data=try await Mp3Local.convert(u,bitrate:bitrate,progress:Progress(totalUnitCount:100))
        try verify(data,channels:1);XCTAssertEqual(before,try Data(contentsOf:u))
    }
    func testStereo48k() async throws {
        let data=try await Mp3Local.convert(fixture("stereo","wav"),bitrate:128,progress:Progress(totalUnitCount:100))
        try verify(data,channels:2)
    }
    func testWithoutAudio() async throws {
        do{_ = try await Mp3Local.convert(fixture("silent","mp4"),bitrate:128,progress:Progress(totalUnitCount:100));XCTFail("Audio required")}
        catch {XCTAssertTrue(error.localizedDescription.count>0)}
    }
    func testCancel() async throws {
        let p=Progress(totalUnitCount:100);p.cancel()
        do{_ = try await Mp3Local.convert(fixture("mono","mp4"),bitrate:128,progress:p);XCTFail("Cancelled conversion succeeded")}
        catch {XCTAssertTrue(error is CancellationError)}
    }
    func testInvalidRate() async throws {
        do{_ = try await Mp3Local.convert(fixture("mono","mp4"),bitrate:999,progress:Progress(totalUnitCount:100));XCTFail("Invalid bitrate accepted")}
        catch {XCTAssertTrue(error.localizedDescription.count>0)}
    }
}
