export function validatePcmWav(body, { maxAudioBytes = 2 * 1024 * 1024, maxAudioSeconds = 30 } = {}) {
  if (!Buffer.isBuffer(body) || body.length < 44 || body.length > maxAudioBytes) {
    const error = new Error('Audio is missing or exceeds the upload limit.');
    error.status = 413;
    throw error;
  }
  const valid = body.toString('ascii', 0, 4) === 'RIFF'
    && body.readUInt32LE(4) === body.length - 8
    && body.toString('ascii', 8, 12) === 'WAVE'
    && body.toString('ascii', 12, 16) === 'fmt '
    && body.readUInt32LE(16) === 16
    && body.readUInt16LE(20) === 1
    && body.readUInt16LE(22) === 1
    && body.readUInt32LE(24) === 16_000
    && body.readUInt16LE(34) === 16
    && body.toString('ascii', 36, 40) === 'data'
    && body.readUInt32LE(40) === body.length - 44;
  if (!valid) {
    const error = new Error('Expected mono 16 kHz, 16-bit PCM WAV audio.');
    error.status = 400;
    throw error;
  }
  const seconds = (body.length - 44) / 32_000;
  if (seconds < 0.3 || seconds > maxAudioSeconds) {
    const error = new Error(`Audio must be between 0.3 and ${maxAudioSeconds} seconds.`);
    error.status = 400;
    throw error;
  }
  return seconds;
}
