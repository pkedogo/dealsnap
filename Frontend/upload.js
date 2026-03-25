/**
 * upload.js — Image upload handling
 *
 * This file owns everything related to getting an image from the user:
 *   - File input (click to browse)
 *   - Drag and drop onto the drop zone
 *   - Reading the file as base64 (for sending to the backend)
 *   - Showing the image preview
 *   - Clearing the image
 *
 * It exposes two functions that app.js uses:
 *   - getUploadedImageBase64()  → returns the current image as a base64 string, or null
 *   - clearImage()              → resets the upload UI back to the drop zone
 *
 * Why split this out from app.js?
 * File handling has its own complexity and lifecycle. Keeping it separate
 * means app.js doesn't need to know about FileReader, drag events, or
 * the preview DOM elements. Each file has one clear job.
 */

// ── Module state ──────────────────────────────────────────────────
// We store the base64 string in module-level state.
// app.js reads it via getUploadedImageBase64() when the user clicks Analyze.
let _uploadedBase64 = null;

// ── DOM references ─────────────────────────────────────────────────
// Resolved once when the script loads, not on every event.
const dropZone    = document.getElementById('dropZone');
const fileInput   = document.getElementById('fileInput');
const previewArea = document.getElementById('previewArea');
const previewImg  = document.getElementById('previewImg');
const previewFile = document.getElementById('previewFilename');

// ── File input change ─────────────────────────────────────────────
// Triggered when the user clicks the drop zone and picks a file.
fileInput.addEventListener('change', function () {
  const file = this.files[0];
  if (file) processFile(file);
});

// ── Drag and drop ─────────────────────────────────────────────────
// dragover: must call preventDefault() to allow dropping.
// dragleave: remove the visual highlight when the drag leaves.
// drop: extract the file from the drag event and process it.

dropZone.addEventListener('dragover', function (e) {
  e.preventDefault();
  this.classList.add('dragover');
});

dropZone.addEventListener('dragleave', function () {
  this.classList.remove('dragover');
});

dropZone.addEventListener('drop', function (e) {
  e.preventDefault();
  this.classList.remove('dragover');

  const file = e.dataTransfer.files[0];
  if (!file) return;

  if (!file.type.startsWith('image/')) {
    // We can call showToast here because upload.js loads before app.js,
    // but showToast is defined in app.js which loads after.
    // Use setTimeout to defer until app.js is ready.
    setTimeout(() => showToast('⚠️ Please drop an image file.'), 100);
    return;
  }

  processFile(file);
});

// ── Core: process a File object ──────────────────────────────────
/**
 * Takes a File object, reads it as base64, stores it, and updates the UI.
 * Called from both the file input change handler and the drop handler.
 */
function processFile(file) {
  const reader = new FileReader();

  reader.onload = function (e) {
    // e.target.result is a data URL: "data:image/jpeg;base64,/9j/4AAQ..."
    // We strip the prefix because the backend (and Anthropic API) only
    // want the raw base64 data part, not the full data URL.
    const dataUrl = e.target.result;
    _uploadedBase64 = dataUrl.split(',')[1];

    // Update the preview UI
    previewImg.src = dataUrl;
    previewFile.textContent = `${file.name} · ${(file.size / 1024).toFixed(0)} KB`;

    // Hide the drop zone, show the preview
    dropZone.style.display = 'none';
    previewArea.removeAttribute('hidden');
  };

  reader.onerror = function () {
    setTimeout(() => showToast('⚠️ Could not read image file.'), 100);
  };

  reader.readAsDataURL(file);
}

// ── Clear / Reset ────────────────────────────────────────────────
/**
 * Reset the upload UI back to the empty drop zone.
 * Called by the "✕ Clear image" button (wired in app.js)
 * and by switchMode() when the user switches back to text search.
 */
function clearImage() {
  _uploadedBase64 = null;
  previewImg.src = '';
  previewFile.textContent = '—';
  fileInput.value = ''; // Reset the file input so the same file can be re-selected
  dropZone.style.display = 'block';
  previewArea.setAttribute('hidden', '');
}

// ── Public getter ────────────────────────────────────────────────
/**
 * Returns the current uploaded image as a base64 string,
 * or null if no image has been uploaded.
 * Called by app.js when the user clicks "Analyze & Find Deals".
 */
function getUploadedImageBase64() {
  return _uploadedBase64;
}