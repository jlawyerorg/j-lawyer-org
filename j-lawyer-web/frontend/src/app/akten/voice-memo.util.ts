/**
 * Editing of voice memos. The samples are 16 bit mono at 16 kHz, the format of the desktop client
 * (AudioUtils.getAudioFormat()), so both clients can edit each other's recordings.
 */
export const SAMPLE_RATE = 16000;

/** Inserts a recording at a position or overwrites what follows it. */
export function applyRecording(memo: Int16Array, recording: Int16Array, at: number, overwrite: boolean): Int16Array {
  const tail = memo.subarray(overwrite ? Math.min(memo.length, at + recording.length) : at);
  const result = new Int16Array(at + recording.length + tail.length);
  result.set(memo.subarray(0, at));
  result.set(recording, at);
  result.set(tail, at + recording.length);
  return result;
}

export function removeRange(memo: Int16Array, from: number, to: number): Int16Array {
  const result = new Int16Array(memo.length - (to - from));
  result.set(memo.subarray(0, from));
  result.set(memo.subarray(to), from);
  return result;
}

/** Converts decoded audio (-1 to 1, one array per channel) to 16 bit mono. */
export function toMono(channels: Float32Array[]): Int16Array {
  const result = new Int16Array(channels[0]?.length ?? 0);
  for (let i = 0; i < result.length; i++) {
    let sum = 0;
    for (const channel of channels) { sum += channel[i]; }
    result[i] = Math.round(Math.max(-1, Math.min(1, sum / channels.length)) * 32767);
  }
  return result;
}

export function toFloat(memo: Int16Array): Float32Array<ArrayBuffer> {
  const result = new Float32Array(memo.length);
  for (let i = 0; i < memo.length; i++) { result[i] = memo[i] / 32768; }
  return result;
}

/** The id of a chunk of a WAV file. */
function chunkId(wav: Uint8Array, at: number): string {
  return String.fromCharCode(...wav.subarray(at, at + 4));
}

/**
 * The transcription of a WAV file, which the desktop client keeps as a comment (ICMT) in the INFO
 * chunk (WavAudioUtils). Null if there is none. The bytes are kept as they are.
 */
export function readComment(wav: Uint8Array): Uint8Array | null {
  const view = new DataView(wav.buffer, wav.byteOffset, wav.byteLength);
  let at = 12;
  while (at + 8 <= wav.length) {
    const size = view.getUint32(at + 4, true);
    if (chunkId(wav, at) === 'LIST' && chunkId(wav, at + 8) === 'INFO') {
      // the desktop client does not always update the size of the INFO chunk, so read on to the end
      at += 12;
      continue;
    }
    if (chunkId(wav, at) === 'ICMT') {
      return wav.slice(at + 8, at + 8 + size);
    }
    at += 8 + size + (size % 2);
  }
  return null;
}

/** A WAV file with the samples and optionally a comment, see {@link readComment}. */
export function encodeWav(memo: Int16Array, comment: Uint8Array | null = null): Uint8Array<ArrayBuffer> {
  const size = memo.length * 2;
  const commentSize = comment ? comment.length + (comment.length % 2) : 0;
  const view = new DataView(new ArrayBuffer(44 + size + (comment ? 20 + commentSize : 0)));
  const text = (at: number, value: string) => [...value].forEach((c, i) => view.setUint8(at + i, c.charCodeAt(0)));
  text(0, 'RIFF');
  view.setUint32(4, view.byteLength - 8, true);
  text(8, 'WAVEfmt ');
  view.setUint32(16, 16, true);
  view.setUint16(20, 1, true); // PCM
  view.setUint16(22, 1, true); // mono
  view.setUint32(24, SAMPLE_RATE, true);
  view.setUint32(28, SAMPLE_RATE * 2, true);
  view.setUint16(32, 2, true);
  view.setUint16(34, 16, true);
  text(36, 'data');
  view.setUint32(40, size, true);
  for (let i = 0; i < memo.length; i++) { view.setInt16(44 + i * 2, memo[i], true); }
  const wav = new Uint8Array(view.buffer);
  if (comment) {
    const at = 44 + size;
    text(at, 'LIST');
    view.setUint32(at + 4, 12 + commentSize, true);
    text(at + 8, 'INFOICMT');
    view.setUint32(at + 16, commentSize, true);
    wav.set(comment, at + 20);
  }
  return wav;
}

/** The loudest sample (0 to 1) of each of `count` equal parts, for drawing the waveform. */
export function peaks(memo: Int16Array, count: number): number[] {
  const result: number[] = [];
  for (let p = 0; p < count; p++) {
    let max = 0;
    for (let i = Math.floor((p * memo.length) / count); i < Math.floor(((p + 1) * memo.length) / count); i++) {
      max = Math.max(max, Math.abs(memo[i]));
    }
    result.push(max / 32768);
  }
  return result;
}

/** A length in samples as m:ss. */
export function duration(samples: number): string {
  const seconds = Math.floor(samples / SAMPLE_RATE);
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;
}
