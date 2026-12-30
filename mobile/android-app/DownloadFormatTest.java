package org.jwvd.portability.qa;
public final class DownloadFormatTest {
    public static void main(String[] args) {
        assert DownloadFormat.audioName("discours.MP4",96).equals("discours-96k.mp3");
        assert DownloadFormat.audioName("discours.mp4",128).equals("discours-128k.mp3");
        assert DownloadFormat.audioName("discours.mp4",192).equals("discours-192k.mp3");
        assert !DownloadFormat.audioName("../a/b.mp4",128).contains("/");
        try { DownloadFormat.audioName("x.mp4",0); throw new AssertionError("bitrate"); } catch(IllegalArgumentException ok) {}
        System.out.println("PASS: 5 output naming and bitrate controls");
    }
}
