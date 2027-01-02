import {
  ChangeDetectionStrategy, Component, computed, DestroyRef, effect, ElementRef, inject, input, OnInit, output, signal, viewChild,
} from '@angular/core';
import { TranslocoModule, TranslocoService } from '@jsverse/transloco';
import { DocumentContentService } from '../shared/document-content.service';
import { base64ToBytes, bytesToBase64 } from '../shared/document-preview.models';
import { IconComponent } from '../shared/icon.component';
import { CaseDocument } from './case.models';
import { CasesService } from './cases.service';
import { FolderOption } from './document-actions.component';
import { uniqueFileName } from './send-filing.util';
import { applyRecording, duration, encodeWav, peaks, readComment, removeRange, SAMPLE_RATE, toFloat, toMono } from './voice-memo.util';

const LAST_DEVICE_KEY = 'jl.voiceMemo.device';

/**
 * Records a voice memo or edits an existing one (desktop: AddVoiceMemoDialog): further recordings
 * are inserted or overwrite at the cursor, a selected range can be deleted or played.
 */
@Component({
  selector: 'jl-voice-memo-dialog',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslocoModule, IconComponent],
  template: `
    <div class="ed-backdrop" (click)="close()"></div>
    <div class="ed-dialog" role="dialog" aria-modal="true" [attr.aria-label]="'akten.voiceMemo.title' | transloco" (keydown.escape)="close()">
      <header class="ed-head"><h2>{{ (doc() ? 'akten.voiceMemo.edit' : 'akten.voiceMemo.title') | transloco }}</h2></header>
      <div class="ed-body">
        <canvas #wave class="wave" width="1040" height="160" tabindex="0" role="slider" aria-valuemin="0"
                [attr.aria-label]="'akten.voiceMemo.position' | transloco" [attr.aria-valuemax]="memo().length" [attr.aria-valuenow]="cursor()" [attr.aria-valuetext]="time(cursor())"
                (pointerdown)="select($event, true)" (pointermove)="select($event, false)" (pointerup)="selecting = false"
                (keydown.arrowleft)="step($event, -1)" (keydown.arrowright)="step($event, 1)"></canvas>
        <div class="row">
          <span class="state" role="status">
            @if (state() === 'recording') { <b class="rec">● {{ time(recorded()) }}</b> {{ 'akten.voiceMemo.recording' | transloco }} }
            @else { {{ time(cursor()) }} / {{ time(memo().length) }} @if (range(); as r) { · {{ 'akten.voiceMemo.selection' | transloco: { from: time(r[0]), to: time(r[1]) } }} } }
          </span>
          <button type="button" class="btn-ghost btn-sm" [disabled]="!memo().length || (state() !== 'idle' && state() !== 'playing')" (click)="state() === 'playing' ? stopPlaying() : play()">
            <jl-icon [name]="state() === 'playing' ? 'stop' : 'play'" [size]="14" /> {{ (state() === 'playing' ? 'akten.voiceMemo.stop' : 'akten.voiceMemo.play') | transloco }}</button>
          <button type="button" class="btn-ghost btn-sm" [disabled]="!range() || state() !== 'idle'" (click)="removeSelection()">{{ 'akten.voiceMemo.delete' | transloco }}</button>
          <button type="button" class="btn-ghost btn-sm" [disabled]="!history().length || state() !== 'idle'" (click)="undo()">{{ 'akten.voiceMemo.undo' | transloco }}</button>
        </div>
        <div class="row">
          <button type="button" class="btn-ghost record" [class.on]="state() === 'recording'" [disabled]="state() !== 'idle' && state() !== 'recording'" (click)="state() === 'recording' ? stopRecording() : record()">
            <jl-icon [name]="state() === 'recording' ? 'stop' : 'mic'" [size]="16" /> {{ (state() === 'recording' ? 'akten.voiceMemo.pause' : memo().length ? 'akten.voiceMemo.resume' : 'akten.voiceMemo.record') | transloco }}</button>
          @if (memo().length && state() !== 'recording') {
            <label><input type="radio" name="vm-mode" [checked]="!overwrite()" (change)="overwrite.set(false)" /> {{ 'akten.voiceMemo.insert' | transloco }}</label>
            <label><input type="radio" name="vm-mode" [checked]="overwrite()" (change)="overwrite.set(true)" /> {{ 'akten.voiceMemo.overwrite' | transloco }}</label>
          }
          @if (devices().length > 1) {
            <select #dv [disabled]="state() === 'recording'" (change)="pickDevice(dv.value)" [attr.aria-label]="'akten.voiceMemo.device' | transloco">
              @for (d of devices(); track d.deviceId) { <option [value]="d.deviceId" [selected]="d.deviceId === device()">{{ d.label }}</option> }
            </select>
          }
        </div>
        @if (!doc()) {
          <label class="ed-field"><span>{{ 'akten.newNote.fileName' | transloco }}</span>
            <input #fn type="text" [value]="fileName()" [disabled]="state() === 'saving'" (input)="fileName.set(fn.value)" /></label>
          <label class="ed-field"><span>{{ 'akten.docs.targetFolder' | transloco }}</span>
            <select #fo [disabled]="state() === 'saving'" (change)="folderId.set(fo.value)">
              @for (f of folders(); track f.id) { <option [value]="f.id" [selected]="f.id === folderId()">{{ f.isRoot ? ('akten.docs.rootFolder' | transloco) : f.name }}</option> }
            </select></label>
        }
        @if (error()) { <p class="ed-error" role="alert">{{ error() | transloco }}</p> }
      </div>
      <footer class="ed-foot">
        <button type="button" class="btn-ghost" [disabled]="state() === 'saving'" (click)="close()">{{ 'akten.editor.cancel' | transloco }}</button>
        <button type="button" class="btn-primary" [disabled]="!canSave()" (click)="save()">{{ 'akten.editor.save' | transloco }}</button>
      </footer>
    </div>
  `,
  styleUrls: ['../settings/finance-editor.css'],
  styles: [`
    .wave { display: block; width: 100%; height: 80px; border: 1px solid var(--jl-line-strong); border-radius: 8px; background: var(--jl-surface-alt); color: var(--jl-blue); cursor: text; touch-action: none; }
    .wave:focus-visible { outline: 2px solid var(--jl-blue); }
    .row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 12px; font-size: .84rem; }
    .row button { display: inline-flex; align-items: center; gap: 6px; }
    .row select { flex: 1 1 140px; min-width: 0; }
    .state { flex: 1 1 auto; color: var(--jl-ink-soft); font-variant-numeric: tabular-nums; }
    .rec { color: var(--jl-red); }
    .record.on { border-color: var(--jl-red); color: var(--jl-red); }
  `],
})
export class VoiceMemoDialogComponent implements OnInit {
  readonly caseId = input.required<string>();
  /** A WAV document to edit; null to record a new one. */
  readonly doc = input<CaseDocument | null>(null);
  readonly folders = input<FolderOption[]>([]);
  readonly initialFolderId = input('');
  readonly existingNames = input<string[]>([]);
  readonly saved = output<void>();
  readonly closed = output<void>();

  private readonly cases = inject(CasesService);
  private readonly contents = inject(DocumentContentService);
  private readonly transloco = inject(TranslocoService);
  private readonly canvas = viewChild<ElementRef<HTMLCanvasElement>>('wave');

  protected readonly state = signal<'idle' | 'loading' | 'recording' | 'playing' | 'saving'>('idle');
  protected readonly memo = signal(new Int16Array(0) as Int16Array);
  /** Previous versions of the memo, the latest last. */
  protected readonly history = signal<Int16Array[]>([]);
  protected readonly cursor = signal(0);
  protected readonly recorded = signal(0);
  protected readonly overwrite = signal(false);
  protected readonly devices = signal<MediaDeviceInfo[]>([]);
  protected readonly device = signal(readDevice());
  protected readonly fileName = signal('');
  protected readonly folderId = signal('');
  protected readonly error = signal('');
  private readonly anchor = signal<number | null>(null);
  /** The selected samples; clicks and tiny movements select nothing. */
  protected readonly range = computed<[number, number] | null>(() => {
    const from = this.anchor();
    const to = this.cursor();
    return from === null || Math.abs(from - to) < SAMPLE_RATE / 20 ? null : [Math.min(from, to), Math.max(from, to)];
  });
  protected readonly canSave = computed(() => this.state() === 'idle' && this.memo().length > 0 && (this.doc() ? this.history().length > 0 : !!this.fileName().trim()));
  protected readonly time = duration;
  protected selecting = false;

  /** The transcription stored in the edited document. */
  private comment: Uint8Array | null = null;
  private audio: AudioContext | null = null;
  private source: AudioBufferSourceNode | null = null;
  private recorder: MediaRecorder | null = null;
  private timer = 0;
  private destroyed = false;

  constructor() {
    effect(() => this.draw());
    inject(DestroyRef).onDestroy(() => {
      this.destroyed = true;
      clearInterval(this.timer);
      if (this.recorder?.state === 'recording') { this.recorder.stop(); }
      this.recorder?.stream.getTracks().forEach((t) => t.stop());
      void this.audio?.close();
    });
  }

  ngOnInit(): void {
    this.folderId.set(this.initialFolderId());
    const doc = this.doc();
    if (doc) {
      this.state.set('loading');
      this.contents.content(doc.id).subscribe({
        next: async (dto) => {
          try {
            const wav = base64ToBytes((dto.base64content ?? '').replace(/\s/g, ''));
            this.comment = readComment(wav); // decoding takes the buffer away
            this.memo.set(await this.decode(wav.buffer));
            this.cursor.set(this.memo().length);
            this.state.set('idle');
          } catch {
            this.error.set('akten.voiceMemo.error.load');
          }
        },
        error: () => this.error.set('akten.voiceMemo.error.load'),
      });
      return;
    }
    // sv: yyyy-MM-dd in local time
    this.fileName.set(`${new Date().toLocaleDateString('sv')}_${this.transloco.translate('akten.voiceMemo.name')}`);
  }

  protected async record(): Promise<void> {
    this.error.set('');
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === 'undefined') {
      // browsers only offer the microphone on https pages and localhost
      this.error.set(window.isSecureContext ? 'akten.voiceMemo.error.unsupported' : 'akten.voiceMemo.error.insecure');
      return;
    }
    this.state.set('loading');
    try {
      const device = this.device();
      const stream = await navigator.mediaDevices.getUserMedia({ audio: device ? { deviceId: device } : true });
      if (this.destroyed) { stream.getTracks().forEach((t) => t.stop()); return; }
      const chunks: Blob[] = [];
      const recorder = new MediaRecorder(stream);
      this.recorder = recorder;
      recorder.ondataavailable = (e) => chunks.push(e.data);
      recorder.onstop = () => void this.finish(stream, chunks);
      recorder.start(1000);
      const started = Date.now();
      this.recorded.set(0);
      this.timer = window.setInterval(() => this.recorded.set(((Date.now() - started) / 1000) * SAMPLE_RATE), 250);
      this.state.set('recording');
      // names are only known after the permission was given
      const devices = (await navigator.mediaDevices.enumerateDevices()).filter((d) => d.kind === 'audioinput' && d.label);
      this.devices.set(devices);
      if (!devices.some((d) => d.deviceId === device)) { this.device.set(stream.getAudioTracks()[0]?.getSettings().deviceId ?? ''); }
    } catch (e) {
      if (this.state() === 'recording') { return; }
      this.state.set('idle');
      const name = (e as Error).name;
      this.error.set(name === 'NotAllowedError' ? 'akten.voiceMemo.error.denied' : name === 'NotFoundError' ? 'akten.voiceMemo.error.noDevice' : 'akten.voiceMemo.error.start');
    }
  }

  protected stopRecording(): void {
    clearInterval(this.timer);
    this.state.set('loading');
    this.recorder?.stop();
  }

  private async finish(stream: MediaStream, chunks: Blob[]): Promise<void> {
    stream.getTracks().forEach((t) => t.stop());
    clearInterval(this.timer);
    if (this.destroyed) { return; }
    try {
      const recording = await this.decode(await new Blob(chunks, { type: chunks[0]?.type }).arrayBuffer());
      const at = this.cursor();
      this.change(applyRecording(this.memo(), recording, at, this.overwrite()), at + recording.length);
    } catch {
      this.error.set('akten.voiceMemo.error.decode');
    }
    this.state.set('idle');
  }

  protected pickDevice(id: string): void {
    this.device.set(id);
    try { localStorage.setItem(LAST_DEVICE_KEY, id); } catch { /* private mode */ }
  }

  /** Plays the selection, or from the cursor to the end. */
  protected play(): void {
    const memo = this.memo();
    const range = this.range();
    const from = range ? range[0] : this.cursor() >= memo.length ? 0 : this.cursor();
    const to = range ? range[1] : memo.length;
    const audio = this.context();
    void audio.resume();
    const buffer = audio.createBuffer(1, to - from, SAMPLE_RATE);
    buffer.copyToChannel(toFloat(memo.subarray(from, to)), 0);
    const source = audio.createBufferSource();
    source.buffer = buffer;
    source.connect(audio.destination);
    source.onended = () => { if (this.source === source) { this.stopPlaying(); if (!range) { this.cursor.set(0); } } };
    source.start();
    this.source = source;
    this.state.set('playing');
    if (!range) {
      this.anchor.set(null);
      const started = audio.currentTime;
      this.timer = window.setInterval(() => this.cursor.set(Math.min(to, from + Math.round((audio.currentTime - started) * SAMPLE_RATE))), 100);
    }
  }

  protected stopPlaying(): void {
    clearInterval(this.timer);
    const source = this.source;
    this.source = null;
    source?.stop();
    if (this.state() === 'playing') { this.state.set('idle'); }
  }

  protected removeSelection(): void {
    const range = this.range();
    if (range) { this.change(removeRange(this.memo(), range[0], range[1]), range[0]); }
  }

  protected undo(): void {
    const previous = this.history().at(-1);
    if (!previous) { return; }
    this.history.update((h) => h.slice(0, -1));
    this.anchor.set(null);
    this.memo.set(previous);
    this.cursor.set(previous.length);
  }

  protected select(event: PointerEvent, start: boolean): void {
    if (this.state() !== 'idle' || (!start && !this.selecting)) { return; }
    const box = (event.currentTarget as HTMLElement).getBoundingClientRect();
    const position = Math.round(Math.max(0, Math.min(1, (event.clientX - box.left) / box.width)) * this.memo().length);
    if (start) {
      this.selecting = true;
      (event.currentTarget as HTMLElement).setPointerCapture?.(event.pointerId);
      this.anchor.set(position);
    }
    this.cursor.set(position);
  }

  /** Moves the cursor by a second, with the shift key the selection is extended. */
  protected step(event: Event, direction: number): void {
    if (this.state() !== 'idle') { return; }
    event.preventDefault();
    if (!(event as KeyboardEvent).shiftKey) { this.anchor.set(null); } else if (this.anchor() === null) { this.anchor.set(this.cursor()); }
    this.cursor.update((c) => Math.max(0, Math.min(this.memo().length, c + direction * SAMPLE_RATE)));
  }

  protected save(): void {
    if (!this.canSave()) { return; }
    this.state.set('saving');
    this.error.set('');
    const content = bytesToBase64(encodeWav(this.memo(), this.comment));
    const doc = this.doc();
    const name = this.fileName().trim().replace(/[\\/:*?"<>|]+/g, '_');
    const unique = uniqueFileName(name.toLowerCase().endsWith('.wav') ? name : `${name}.wav`, new Set(this.existingNames().map((n) => n.toLowerCase())));
    const folder = this.folders().find((f) => f.id === this.folderId() && !f.isRoot)?.id;
    (doc ? this.cases.replaceDocumentContent(doc.id, content) : this.cases.uploadDocument(this.caseId(), unique, content, folder)).subscribe({
      next: () => this.saved.emit(),
      error: () => { this.state.set('idle'); this.error.set('akten.voiceMemo.error.save'); },
    });
  }

  protected close(): void {
    if (this.state() === 'saving') { return; }
    if ((this.history().length || this.state() === 'recording') && !confirm(this.transloco.translate('akten.voiceMemo.discard'))) { return; }
    this.closed.emit();
  }

  private change(memo: Int16Array, cursor: number): void {
    this.history.update((h) => [...h.slice(-19), this.memo()]);
    this.anchor.set(null);
    this.memo.set(memo);
    this.cursor.set(cursor);
  }

  /** Decoding with this context also converts the sample rate. */
  private context(): AudioContext {
    this.audio ??= new AudioContext({ sampleRate: SAMPLE_RATE });
    return this.audio;
  }

  private async decode(data: ArrayBuffer): Promise<Int16Array> {
    const buffer = await this.context().decodeAudioData(data);
    return toMono(Array.from({ length: buffer.numberOfChannels }, (_, i) => buffer.getChannelData(i)));
  }

  private readonly bars = computed(() => peaks(this.memo(), 260));

  private draw(): void {
    const canvas = this.canvas()?.nativeElement;
    const memo = this.memo();
    const range = this.range();
    const cursor = this.cursor();
    const bars = this.bars();
    const g = canvas?.getContext('2d');
    if (!canvas || !g) { return; }
    const { width, height } = canvas;
    g.clearRect(0, 0, width, height);
    if (!memo.length) { return; }
    const x = (sample: number) => (sample / memo.length) * width;
    g.fillStyle = getComputedStyle(canvas).color;
    if (range) {
      g.globalAlpha = 0.2;
      g.fillRect(x(range[0]), 0, x(range[1]) - x(range[0]), height);
      g.globalAlpha = 1;
    }
    bars.forEach((peak, i) => {
      const h = Math.max(2, peak * (height - 8));
      g.fillRect((i * width) / bars.length, (height - h) / 2, width / bars.length - 1, h);
    });
    g.fillStyle = '#d32f2f';
    g.fillRect(Math.min(width - 3, x(cursor)), 0, 3, height);
  }
}

function readDevice(): string {
  try { return localStorage.getItem(LAST_DEVICE_KEY) ?? ''; } catch { return ''; }
}
