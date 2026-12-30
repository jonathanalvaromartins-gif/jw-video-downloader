import Foundation
enum DownloadFormat {
    static func audioName(_ filename:String,bitrate:Int)->String {
        PortableTools.safeName((filename as NSString).deletingPathExtension)+"-"+String(bitrate)+"k.mp3"
    }
    static func outputs(_ filename:String,format:Int,bitrate:Int)->[String] {
        switch format {
        case 1:return [audioName(filename,bitrate:bitrate)]
        case 2:return [filename,audioName(filename,bitrate:bitrate)]
        default:return [filename]
        }
    }
}
#if os(iOS)
import AVFoundation
import Foundation

private final class MP3Sink {
    let file: FileHandle
    init(_ f: FileHandle) {file=f}
}
private func writeMP3(_ bytes: UnsafePointer<UInt8>?,_ count:Int,_ context:UnsafeMutableRawPointer?) -> Int32 {
    guard let bytes,let context else{return -1}
    let s=Unmanaged<MP3Sink>.fromOpaque(context).takeUnretainedValue()
    do {try s.file.write(contentsOf:Data(bytes:bytes,count:count));return 0}
    catch{return -1}
}

enum Mp3Local {
    static func convert(_ url:URL,bitrate:Int,progress:Progress) async throws -> Data {
        guard [96,128,192].contains(bitrate) else {throw Catalog.Failure(message:"Qualité MP3 invalide.")}
        let scoped=url.startAccessingSecurityScopedResource();defer{if scoped{url.stopAccessingSecurityScopedResource()}}
        let asset=AVURLAsset(url:url)
        let duration=CMTimeGetSeconds(try await asset.load(.duration))
        guard duration.isFinite,duration>0,duration<=900 else {throw Catalog.Failure(message:"Limite DEV : 15 minutes.")}
        guard let track=try await asset.loadTracks(withMediaType:.audio).first else {throw Catalog.Failure(message:"Aucune piste audio.")}
        let descriptions=try await track.load(.formatDescriptions)
        guard let description=descriptions.first,let format=CMAudioFormatDescriptionGetStreamBasicDescription(description) else {throw Catalog.Failure(message:"Format audio invalide.")}
        let channels=Int(format.pointee.mChannelsPerFrame)
        guard channels==1 || channels==2 else{throw Catalog.Failure(message:"Audio mono ou stéréo requis.")}
        let reader=try AVAssetReader(asset:asset)
        let output=AVAssetReaderTrackOutput(track:track,outputSettings:[
            AVFormatIDKey:kAudioFormatLinearPCM,AVSampleRateKey:44100,AVNumberOfChannelsKey:channels,
            AVLinearPCMBitDepthKey:16,AVLinearPCMIsFloatKey:false,AVLinearPCMIsBigEndianKey:false,
            AVLinearPCMIsNonInterleaved:false])
        guard reader.canAdd(output) else {throw Catalog.Failure(message:"Décodage audio indisponible.")}
        reader.add(output)
        let temp=FileManager.default.temporaryDirectory.appendingPathComponent("JWVD-MP3-"+UUID().uuidString+".mp3")
        guard FileManager.default.createFile(atPath:temp.path,contents:nil) else {throw Catalog.Failure(message:"Fichier temporaire indisponible.")}
        defer{try? FileManager.default.removeItem(at:temp)}
        let file=try FileHandle(forWritingTo:temp)
        defer {try? file.close()}
        let sink=MP3Sink(file)
        guard let encoder=jwvd_mp3_create(44100,Int32(channels),Int32(bitrate),writeMP3,Unmanaged.passUnretained(sink).toOpaque()) else{throw Catalog.Failure(message:"Encodeur MP3 indisponible.")}
        defer {jwvd_mp3_destroy(encoder);if reader.status == .reading {reader.cancelReading()}}
        guard reader.startReading() else {throw reader.error ?? Catalog.Failure(message:"Décodage impossible.")}
        var framesTotal=0
        while let sample=output.copyNextSampleBuffer() {
            try Task.checkCancellation()
            if progress.isCancelled {throw CancellationError()}
            guard let block=CMSampleBufferGetDataBuffer(sample) else {throw Catalog.Failure(message:"Tampon PCM absent.")}
            let len=CMBlockBufferGetDataLength(block)
            guard len>0,len<=4*1024*1024,len%(channels*2)==0 else {throw Catalog.Failure(message:"Tampon PCM invalide.")}
            var pcm=[Int16](repeating:0,count:len/2)
            let rc=pcm.withUnsafeMutableBytes {p in CMBlockBufferCopyDataBytes(block,atOffset:0,dataLength:len,destination:p.baseAddress!)}
            guard rc==kCMBlockBufferNoErr else {throw Catalog.Failure(message:"Copie PCM impossible.")}
            let frames=len/(channels*2)
            guard framesTotal+frames<=44100*900 else {throw Catalog.Failure(message:"Limite DEV : 15 minutes.")}
            var offset=0
            while offset<frames {
                try Task.checkCancellation();if progress.isCancelled{throw CancellationError()}
                let n=min(4096,frames-offset)
                let code=pcm.withUnsafeBufferPointer{b in jwvd_mp3_write(encoder,b.baseAddress!+offset*channels,n)}
                guard code==0 else {throw Catalog.Failure(message:"Encodage MP3 impossible.")}
                offset+=n;framesTotal+=n
            }
        }
        guard reader.status == .completed,framesTotal>0 else {throw reader.error ?? Catalog.Failure(message:"Piste audio vide ou illisible.")}
        try Task.checkCancellation();if progress.isCancelled {throw CancellationError()}
        guard jwvd_mp3_finish(encoder)==0 else {throw Catalog.Failure(message:"Finalisation MP3 impossible.")}
        try file.synchronize()
        let data=try Data(contentsOf:temp)
        guard !data.isEmpty,data.count<=24*1024*1024 else {throw Catalog.Failure(message:"MP3 invalide.")}
        return data
    }
}
#endif
