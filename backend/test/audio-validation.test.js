import test from 'node:test';
import assert from 'node:assert/strict';
import { validatePcmWav } from '../src/audio-validation.js';

function makeWav(seconds = 1) {
  const pcm = Buffer.alloc(seconds * 16_000 * 2);
  const wav = Buffer.alloc(44 + pcm.length);
  wav.write('RIFF', 0, 'ascii');
  wav.writeUInt32LE(wav.length - 8, 4);
  wav.write('WAVE', 8, 'ascii');
  wav.write('fmt ', 12, 'ascii');
  wav.writeUInt32LE(16, 16);
  wav.writeUInt16LE(1, 20);
  wav.writeUInt16LE(1, 22);
  wav.writeUInt32LE(16_000, 24);
  wav.writeUInt32LE(32_000, 28);
  wav.writeUInt16LE(2, 32);
  wav.writeUInt16LE(16, 34);
  wav.write('data', 36, 'ascii');
  wav.writeUInt32LE(pcm.length, 40);
  pcm.copy(wav, 44);
  return wav;
}

test('accepts supported mono 16 kHz PCM16 WAV', () => {
  assert.equal(validatePcmWav(makeWav(2)), 2);
});

test('rejects malformed WAV and non-buffer input', () => {
  assert.throws(() => validatePcmWav('not audio'), /missing or exceeds/);
  const wav = makeWav(1);
  wav.writeUInt32LE(48_000, 24); // 48 kHz is not accepted by this endpoint.
  assert.throws(() => validatePcmWav(wav), /Expected mono 16 kHz/);
});

test('rejects audio outside the supported duration and size limits', () => {
  assert.throws(() => validatePcmWav(makeWav(0.1)), /between 0.3/);
  assert.throws(() => validatePcmWav(makeWav(2), { maxAudioBytes: 1024 }), /upload limit/);
});
