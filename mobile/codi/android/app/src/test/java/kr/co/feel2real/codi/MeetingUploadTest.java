package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import org.junit.Test;

public class MeetingUploadTest {
  @Test
  public void givenSharedMedia_whenReadingMime_thenSelectTheSupportedRecordingFormat() {
    assertEquals("m4a", MeetingUpload.format("audio/mp4"));
    assertEquals("mp3", MeetingUpload.format("audio/mpeg"));
    assertEquals("mp4", MeetingUpload.format("video/mp4"));
    assertEquals("webm", MeetingUpload.format("audio/webm"));
    assertNull(MeetingUpload.format("text/plain"));
    assertNull(MeetingUpload.format("image/png"));
  }
}
