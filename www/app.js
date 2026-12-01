const STORAGE_KEY = "anime_alarms_v1";
const THEME_KEY = "anime_alarm_theme";
const DB_NAME = "AnimeAlarmMediaDB";
const STORE_NAME = "media";

const DAY_NAMES = ["Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab"];

const DEFAULT_AVATAR =
  "data:image/svg+xml;utf8," +
  encodeURIComponent(
    `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 120 120">
      <rect width="120" height="120" fill="#28243d"/>
      <circle cx="60" cy="46" r="22" fill="#ff6b9d"/>
      <path d="M24 108c4-22 20-34 36-34s32 12 36 34" fill="#ff6b9d"/>
      <text x="60" y="52" font-size="18" text-anchor="middle" fill="#13111c" font-family="sans-serif" font-weight="bold">♪</text>
    </svg>`
  );

// Deteksi bridge native Capacitor Android
function getNativeAlarmPlugin() {
  return window.Capacitor && window.Capacitor.Plugins && window.Capacitor.Plugins.AnimeAlarm
    ? window.Capacitor.Plugins.AnimeAlarm
    : null;
}

let alarms = JSON.parse(localStorage.getItem(STORAGE_KEY) || "[]");
let activeRingingAlarm = null;
let activeAudioElement = null;
let fallbackBeepInterval = null;
let audioCtx = null;
let lastTriggeredStamp = "";

function openMediaDB() {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, 1);
    req.onupgradeneeded = () => {
      req.result.createObjectStore(STORE_NAME);
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

async function saveMediaBlob(key, blob) {
  const db = await openMediaDB();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, "readwrite");
    tx.objectStore(STORE_NAME).put(blob, key);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

async function getMediaBlob(key) {
  const db = await openMediaDB();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, "readonly");
    const req = tx.objectStore(STORE_NAME).get(key);
    req.onsuccess = () => resolve(req.result || null);
    req.onerror = () => reject(req.error);
  });
}

async function deleteMediaBlob(key) {
  const db = await openMediaDB();
  return new Promise((resolve) => {
    const tx = db.transaction(STORE_NAME, "readwrite");
    tx.objectStore(STORE_NAME).delete(key);
    tx.oncomplete = () => resolve();
  });
}

function fileToBase64(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result);
    reader.onerror = () => reject(reader.error);
    reader.readAsDataURL(file);
  });
}

function playFallbackMelody() {
  if (!audioCtx) {
    audioCtx = new (window.AudioContext || window.webkitAudioContext)();
  }
  if (audioCtx.state === "suspended") audioCtx.resume();

  const notes = [523.25, 659.25, 783.99, 1046.5];
  notes.forEach((freq, idx) => {
    const osc = audioCtx.createOscillator();
    const gain = audioCtx.createGain();
    osc.type = "triangle";
    osc.frequency.value = freq;
    gain.gain.setValueAtTime(0.18, audioCtx.currentTime + idx * 0.16);
    gain.gain.exponentialRampToValueAtTime(0.001, audioCtx.currentTime + idx * 0.16 + 0.35);
    osc.connect(gain);
    gain.connect(audioCtx.destination);
    osc.start(audioCtx.currentTime + idx * 0.16);
    osc.stop(audioCtx.currentTime + idx * 0.16 + 0.36);
  });
}

function stopCurrentSound() {
  if (activeAudioElement) {
    activeAudioElement.pause();
    activeAudioElement.currentTime = 0;
    activeAudioElement = null;
  }
  if (fallbackBeepInterval) {
    clearInterval(fallbackBeepInterval);
    fallbackBeepInterval = null;
  }
}

async function startAlarmSound(alarmId, loop = true) {
  stopCurrentSound();
  const audioBlob = await getMediaBlob(`audio_${alarmId}`);
  if (audioBlob) {
    const url = URL.createObjectURL(audioBlob);
    activeAudioElement = new Audio(url);
    activeAudioElement.loop = loop;
    try {
      await activeAudioElement.play();
      return;
    } catch (err) {
      console.warn("Autoplay diblokir, beralih ke nada sintetis:", err);
    }
  }
  playFallbackMelody();
  if (loop) {
    fallbackBeepInterval = setInterval(playFallbackMelody, 1400);
  }
}

function saveAlarms() {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(alarms));
}

async function syncWithNativeState() {
  const nativePlugin = getNativeAlarmPlugin();
  if (!nativePlugin) {
    const statusEl = document.getElementById("audioStatus");
    statusEl.textContent = "Mode Browser: Klik 'Tes / Izin Alarm' sekali agar audio browser aktif.";
    statusEl.className = "audio-status warning";
    return;
  }

  try {
    const res = await nativePlugin.syncState();
    const statusEl = document.getElementById("audioStatus");
    if (res && res.canExact) {
      statusEl.textContent = "AlarmManager Native Aktif — Alarm tetap berbunyi meski aplikasi ditutup!";
      statusEl.className = "audio-status ready";
    } else {
      statusEl.textContent = "Izin Exact Alarm belum aktif. Klik tombol 'Tes / Izin Alarm' di atas.";
      statusEl.className = "audio-status warning";
    }

    if (res && Array.isArray(res.alarms)) {
      const stateMap = new Map(res.alarms.map((item) => [item.id, item.enabled]));
      let changed = false;
      alarms = alarms.map((a) => {
        if (stateMap.has(a.id) && a.enabled !== stateMap.get(a.id)) {
          changed = true;
          return { ...a, enabled: stateMap.get(a.id) };
        }
        return a;
      });
      if (changed) {
        saveAlarms();
        renderAlarms();
      }
    }
  } catch (err) {
    console.warn("Sinkronisasi native gagal:", err);
  }
}

async function renderAlarms() {
  const listEl = document.getElementById("alarmList");
  listEl.innerHTML = "";

  if (alarms.length === 0) {
    listEl.innerHTML = `
      <div class="empty-state">
        Belum ada alarm. Klik <strong>+ Tambah Alarm</strong> untuk mengatur jadwal dan suara karaktermu.
      </div>`;
    return;
  }

  const sorted = [...alarms].sort((a, b) => a.time.localeCompare(b.time));

  for (const alarm of sorted) {
    const imgBlob = await getMediaBlob(`img_${alarm.id}`);
    const imgUrl = imgBlob ? URL.createObjectURL(imgBlob) : DEFAULT_AVATAR;

    const repeatText =
      alarm.days && alarm.days.length > 0
        ? alarm.days.map((d) => DAY_NAMES[d]).join(", ")
        : "Sekali jalan";

    const card = document.createElement("div");
    card.className = `alarm-card ${alarm.enabled ? "" : "disabled"}`;
    card.innerHTML = `
      <div class="alarm-left">
        <img class="alarm-thumb" src="${imgUrl}" alt="${alarm.charName}" />
        <div class="alarm-info">
          <div class="alarm-time-display">${alarm.time}</div>
          <div class="alarm-meta">${alarm.label} • <strong>${alarm.charName}</strong></div>
          <div class="alarm-badges">
            <span class="badge">${repeatText}</span>
            <span class="badge">${alarm.audioName || "Alarm Bawaan"}</span>
          </div>
        </div>
      </div>
      <div class="alarm-controls">
        <button class="btn btn-secondary" data-edit="${alarm.id}">Edit</button>
        <button class="btn btn-danger" data-delete="${alarm.id}">Hapus</button>
        <label class="switch">
          <input type="checkbox" data-toggle="${alarm.id}" ${alarm.enabled ? "checked" : ""} />
          <span class="slider"></span>
        </label>
      </div>
    `;
    listEl.appendChild(card);
  }
}

const modal = document.getElementById("alarmModal");
const form = document.getElementById("alarmForm");

function openModal(alarm = null) {
  form.reset();
  document.querySelectorAll("#daysPicker input").forEach((cb) => (cb.checked = false));

  if (alarm) {
    document.getElementById("modalTitle").textContent = "Edit Alarm";
    document.getElementById("alarmId").value = alarm.id;
    document.getElementById("alarmTime").value = alarm.time;
    document.getElementById("alarmLabel").value = alarm.label;
    document.getElementById("charName").value = alarm.charName;
    document.getElementById("charQuote").value = alarm.charQuote;
    document.getElementById("currentAudioName").textContent = `Tersimpan: ${alarm.audioName || "Alarm Bawaan"}`;
    document.getElementById("currentImageName").textContent = `Tersimpan: ${alarm.imageName || "Avatar Bawaan"}`;
    (alarm.days || []).forEach((d) => {
      const cb = document.querySelector(`#daysPicker input[value="${d}"]`);
      if (cb) cb.checked = true;
    });
  } else {
    document.getElementById("modalTitle").textContent = "Tambah Alarm Baru";
    document.getElementById("alarmId").value = "";
    document.getElementById("currentAudioName").textContent = "Default: Nada dering alarm bawaan";
    document.getElementById("currentImageName").textContent = "Default: Avatar ikon bawaan";
  }
  modal.classList.remove("hidden");
}

function closeModal() {
  stopCurrentSound();
  modal.classList.add("hidden");
}

document.getElementById("openModalBtn").addEventListener("click", () => openModal());
document.getElementById("closeModalBtn").addEventListener("click", closeModal);

document.getElementById("previewSoundBtn").addEventListener("click", async () => {
  const fileInput = document.getElementById("audioFile");
  const existingId = document.getElementById("alarmId").value;

  stopCurrentSound();
  if (fileInput.files && fileInput.files[0]) {
    const url = URL.createObjectURL(fileInput.files[0]);
    activeAudioElement = new Audio(url);
    activeAudioElement.play();
  } else if (existingId) {
    await startAlarmSound(existingId, false);
  } else {
    playFallbackMelody();
  }
});

form.addEventListener("submit", async (e) => {
  e.preventDefault();
  const existingId = document.getElementById("alarmId").value;
  const id = existingId || Date.now().toString();

  const selectedDays = Array.from(document.querySelectorAll("#daysPicker input:checked")).map((cb) =>
    Number(cb.value)
  );

  const audioFile = document.getElementById("audioFile").files[0];
  const imageFile = document.getElementById("imageFile").files[0];

  const prevAlarm = alarms.find((a) => a.id === id);

  let audioBase64 = null;
  let imageBase64 = null;

  if (audioFile) {
    await saveMediaBlob(`audio_${id}`, audioFile);
    audioBase64 = await fileToBase64(audioFile);
  }
  if (imageFile) {
    await saveMediaBlob(`img_${id}`, imageFile);
    imageBase64 = await fileToBase64(imageFile);
  }

  const alarmData = {
    id,
    time: document.getElementById("alarmTime").value,
    label: document.getElementById("alarmLabel").value.trim(),
    charName: document.getElementById("charName").value.trim() || "Assistant",
    charQuote: document.getElementById("charQuote").value.trim() || "Waktunya bangun!",
    days: selectedDays,
    audioName: audioFile ? audioFile.name : prevAlarm?.audioName || "Alarm Bawaan",
    imageName: imageFile ? imageFile.name : prevAlarm?.imageName || "Avatar Bawaan",
    enabled: true,
  };

  if (existingId) {
    alarms = alarms.map((a) => (a.id === id ? alarmData : a));
  } else {
    alarms.push(alarmData);
  }

  saveAlarms();

  // Daftarkan ke Android AlarmManager Native jika berjalan di APK
  const nativePlugin = getNativeAlarmPlugin();
  if (nativePlugin) {
    try {
      await nativePlugin.scheduleAlarm({
        id: alarmData.id,
        time: alarmData.time,
        label: alarmData.label,
        charName: alarmData.charName,
        charQuote: alarmData.charQuote,
        days: alarmData.days,
        enabled: true,
        audioBase64,
        imageBase64,
      });
    } catch (err) {
      console.error("Gagal menjadwalkan native alarm:", err);
    }
  }

  closeModal();
  renderAlarms();
  syncWithNativeState();
});

document.getElementById("alarmList").addEventListener("click", async (e) => {
  const editId = e.target.getAttribute("data-edit");
  const deleteId = e.target.getAttribute("data-delete");

  if (editId) {
    const target = alarms.find((a) => a.id === editId);
    if (target) openModal(target);
  }

  if (deleteId) {
    alarms = alarms.filter((a) => a.id !== deleteId);
    await deleteMediaBlob(`audio_${deleteId}`);
    await deleteMediaBlob(`img_${deleteId}`);
    saveAlarms();

    const nativePlugin = getNativeAlarmPlugin();
    if (nativePlugin) {
      try {
        await nativePlugin.deleteAlarm({ id: deleteId });
      } catch (err) {
        console.error("Gagal menghapus native alarm:", err);
      }
    }

    renderAlarms();
  }
});

document.getElementById("alarmList").addEventListener("change", async (e) => {
  const toggleId = e.target.getAttribute("data-toggle");
  if (toggleId) {
    const isEnabled = e.target.checked;
    let targetAlarm = null;

    alarms = alarms.map((a) => {
      if (a.id === toggleId) {
        targetAlarm = { ...a, enabled: isEnabled };
        return targetAlarm;
      }
      return a;
    });
    saveAlarms();

    const nativePlugin = getNativeAlarmPlugin();
    if (nativePlugin && targetAlarm) {
      try {
        if (isEnabled) {
          await nativePlugin.scheduleAlarm({
            id: targetAlarm.id,
            time: targetAlarm.time,
            label: targetAlarm.label,
            charName: targetAlarm.charName,
            charQuote: targetAlarm.charQuote,
            days: targetAlarm.days || [],
            enabled: true,
          });
        } else {
          await nativePlugin.cancelAlarm({ id: toggleId });
        }
      } catch (err) {
        console.error("Gagal toggle native alarm:", err);
      }
    }

    renderAlarms();
  }
});

// --- Trigger Fallback Browser (hanya jalan jika BUKAN APK Native) ---
async function triggerWebAlarm(alarm) {
  activeRingingAlarm = alarm;
  const imgBlob = await getMediaBlob(`img_${alarm.id}`);
  document.getElementById("ringingAvatar").src = imgBlob
    ? URL.createObjectURL(imgBlob)
    : DEFAULT_AVATAR;
  document.getElementById("ringingCharName").textContent = alarm.charName;
  document.getElementById("ringingTime").textContent = alarm.time;
  document.getElementById("ringingLabel").textContent = alarm.label;
  document.getElementById("ringingQuote").textContent = `"${alarm.charQuote}"`;

  document.getElementById("ringingOverlay").classList.remove("hidden");
  await startAlarmSound(alarm.id, true);

  if (!alarm.days || alarm.days.length === 0) {
    alarms = alarms.map((a) => (a.id === alarm.id ? { ...a, enabled: false } : a));
    saveAlarms();
    renderAlarms();
  }
}

document.getElementById("dismissBtn").addEventListener("click", () => {
  stopCurrentSound();
  activeRingingAlarm = null;
  document.getElementById("ringingOverlay").classList.add("hidden");
});

document.getElementById("snoozeBtn").addEventListener("click", () => {
  stopCurrentSound();
  document.getElementById("ringingOverlay").classList.add("hidden");

  if (activeRingingAlarm) {
    const now = new Date(Date.now() + 5 * 60 * 1000);
    const hh = String(now.getHours()).padStart(2, "0");
    const mm = String(now.getMinutes()).padStart(2, "0");

    const snoozeAlarm = {
      ...activeRingingAlarm,
      id: activeRingingAlarm.id,
      time: `${hh}:${mm}`,
      label: `${activeRingingAlarm.label} (Snooze)`,
      days: [],
      enabled: true,
    };
    alarms.push(snoozeAlarm);
    saveAlarms();
    renderAlarms();
    activeRingingAlarm = null;
  }
});

function updateClock() {
  const now = new Date();
  const hh = String(now.getHours()).padStart(2, "0");
  const mm = String(now.getMinutes()).padStart(2, "0");
  const ss = String(now.getSeconds()).padStart(2, "0");
  const currentTime = `${hh}:${mm}`;

  document.getElementById("liveClock").textContent = `${currentTime}:${ss}`;
  document.getElementById("liveDate").textContent = now.toLocaleDateString("id-ID", {
    weekday: "long",
    day: "numeric",
    month: "long",
    year: "numeric",
  });

  // Jika berjalan di APK Native, biarkan Android AlarmManager yang menangani bunyi alarm
  if (getNativeAlarmPlugin()) {
    return;
  }

  if (now.getSeconds() === 0) {
    const todayIndex = now.getDay();
    const dateKey = `${now.toDateString()}-${currentTime}`;

    for (const alarm of alarms) {
      if (!alarm.enabled) continue;
      if (alarm.time !== currentTime) continue;

      const matchesDay = !alarm.days || alarm.days.length === 0 || alarm.days.includes(todayIndex);
      const stamp = `${alarm.id}-${dateKey}`;

      if (matchesDay && lastTriggeredStamp !== stamp) {
        lastTriggeredStamp = stamp;
        triggerWebAlarm(alarm);
        break;
      }
    }
  }
}

const themeSelect = document.getElementById("themeSelect");
const savedTheme = localStorage.getItem(THEME_KEY) || "sakura";
document.body.setAttribute("data-theme", savedTheme);
themeSelect.value = savedTheme;

themeSelect.addEventListener("change", (e) => {
  document.body.setAttribute("data-theme", e.target.value);
  localStorage.setItem(THEME_KEY, e.target.value);
});

document.getElementById("unlockAudioBtn").addEventListener("click", async () => {
  const nativePlugin = getNativeAlarmPlugin();
  if (nativePlugin) {
    await nativePlugin.requestExactAlarmPermission();
    await syncWithNativeState();
    return;
  }

  if (!audioCtx) {
    audioCtx = new (window.AudioContext || window.webkitAudioContext)();
  }
  if (audioCtx.state === "suspended") audioCtx.resume();
  const statusEl = document.getElementById("audioStatus");
  statusEl.textContent = "Audio browser aktif! Biarkan tab terbuka agar alarm berbunyi.";
  statusEl.className = "audio-status ready";
});

document.addEventListener("visibilitychange", () => {
  if (!document.hidden) {
    syncWithNativeState();
  }
});

renderAlarms();
syncWithNativeState();
updateClock();
setInterval(updateClock, 1000);
