package org.jwvd.portability.qa;
import android.content.Context;
import android.media.*;
import android.net.Uri;
import java.io.*;
import java.nio.*;
final class Mp3Audio {
    static final boolean available;
    static {boolean ok=false;try{System.loadLibrary("jwvd_mp3");ok=true;}catch(UnsatisfiedLinkError ignored){}available=ok;}
    private static native long open(String path,int hz,int channels,int bitrate);
    private static native int write(long handle,short[] pcm,int frames);
    private static native int finish(long handle);
    private static native void close(long handle);
    static void convert(Context ctx,Uri uri,File target,int bitrate,CatalogClient.Cancel cancel) throws Exception {
        if(!available)throw new IOException("Encodeur MP3 non inclus");
        MediaExtractor extractor=new MediaExtractor();MediaCodec codec=null;long handle=0;
        try{
            extractor.setDataSource(ctx,uri,null);
            MediaFormat input=null;int track=-1;
            for(int i=0;i<extractor.getTrackCount();i++){MediaFormat f=extractor.getTrackFormat(i);String mime=f.getString(MediaFormat.KEY_MIME);if(mime!=null&&mime.startsWith("audio/")){input=f;track=i;break;}}
            if(track<0)throw new IOException("Aucune piste audio");
            if(input.containsKey(MediaFormat.KEY_DURATION)&&input.getLong(MediaFormat.KEY_DURATION)>1800L*1000000)throw new IOException("Limite DEV : 30 minutes");
            extractor.selectTrack(track);codec=MediaCodec.createDecoderByType(input.getString(MediaFormat.KEY_MIME));codec.configure(input,null,null,0);codec.start();
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();boolean inDone=false,outDone=false;
            int rate=input.getInteger(MediaFormat.KEY_SAMPLE_RATE),channels=input.getInteger(MediaFormat.KEY_CHANNEL_COUNT),encoding=AudioFormat.ENCODING_PCM_16BIT;
            long total=0,last=android.os.SystemClock.elapsedRealtime();short[] samples=new short[4096*2];
            while(!outDone){
                if(cancel.cancelled()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Conversion interrompue");
                if(android.os.SystemClock.elapsedRealtime()-last>15000)throw new IOException("Décodage sans progression");
                if(!inDone){int i=codec.dequeueInputBuffer(10000);if(i>=0){ByteBuffer b=codec.getInputBuffer(i);if(b==null)throw new IOException("Tampon absent");b.clear();int n=extractor.readSampleData(b,0);if(n<0){codec.queueInputBuffer(i,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inDone=true;}else{codec.queueInputBuffer(i,0,n,extractor.getSampleTime(),0);extractor.advance();}last=android.os.SystemClock.elapsedRealtime();}}
                int i=codec.dequeueOutputBuffer(info,10000);
                if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){if(handle!=0)throw new IOException("Changement de format audio");MediaFormat f=codec.getOutputFormat();rate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);channels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);encoding=f.containsKey(MediaFormat.KEY_PCM_ENCODING)?f.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;}
                else if(i>=0){
                    try{
                        ByteBuffer b=codec.getOutputBuffer(i);
                        if(b!=null&&info.size>0){
                            if(rate<8000||rate>192000||(channels!=1&&channels!=2))throw new IOException("Audio mono ou stéréo requis");
                            int bytes=encoding==AudioFormat.ENCODING_PCM_FLOAT?4:encoding==AudioFormat.ENCODING_PCM_16BIT?2:0;
                            if(bytes==0||info.size%(bytes*channels)!=0)throw new IOException("Format PCM non pris en charge");
                            if(handle==0){handle=open(target.getAbsolutePath(),rate,channels,bitrate);if(handle==0)throw new IOException("Encodeur indisponible");}
                            b.order(ByteOrder.LITTLE_ENDIAN);b.position(info.offset);b.limit(info.offset+info.size);
                            while(b.remaining()>0){
                                int frames=Math.min(4096,b.remaining()/(channels*bytes));
                                if(total+frames>rate*1800L)throw new IOException("Limite DEV : 30 minutes");
                                for(int j=0;j<frames*channels;j++){if(bytes==2)samples[j]=b.getShort();else{float x=b.getFloat();samples[j]=(short)Math.round(Math.max(-1f,Math.min(1f,Float.isFinite(x)?x:0f))*32767f);}}
                                if(write(handle,samples,frames)!=0)throw new IOException("Échec encodage MP3");
                                total+=frames;
                            }
                        }
                    }finally{codec.releaseOutputBuffer(i,false);}
                    outDone=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;last=android.os.SystemClock.elapsedRealtime();
                }
            }
            if(cancel.cancelled()||handle==0||total==0||finish(handle)!=0||target.length()==0)throw new IOException("MP3 vide, interrompu ou invalide");
        }finally{if(handle!=0)close(handle);if(codec!=null){try{codec.stop();}catch(Exception ignored){}codec.release();}extractor.release();}
    }
}
