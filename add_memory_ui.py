from pathlib import Path

p = Path("templates/index.html")
s = p.read_text()

button_marker = '<button onclick="toggleHistory()">HISTORY</button>'

button = '''
<button onclick="toggleMemoryManager()">🧠 MEMORY</button>
'''

if 'onclick="toggleMemoryManager()"' not in s:
    if button_marker not in s:
        raise SystemExit("HISTORY button not found")
    s = s.replace(button_marker, button_marker + button, 1)

panel_marker = '<script>'
panel = '''
<div id="memoryPanel" style="display:none;margin-top:15px;padding:15px;background:#111c30;border:1px solid #00eaff;border-radius:12px;">
  <h3 style="color:#00eaff">🧠 DREAM MEMORY MANAGER</h3>
  <input id="memoryCategory" placeholder="Category (preference, instruction...)"
    style="width:100%;padding:10px;margin:6px 0;background:#080d19;color:white;border:1px solid #00eaff;border-radius:8px;box-sizing:border-box;">
  <textarea id="memoryContent" placeholder="Write something DREAM should remember..."
    style="width:100%;padding:10px;margin:6px 0;background:#080d19;color:white;border:1px solid #00eaff;border-radius:8px;box-sizing:border-box;"></textarea>
  <button onclick="saveDreamMemory()">＋ SAVE MEMORY</button>
  <div id="memoryList" style="margin-top:12px;color:white;"></div>
</div>

'''

if 'id="memoryPanel"' not in s:
    if panel_marker not in s:
        raise SystemExit("Script marker not found")
    s = s.replace(panel_marker, panel + panel_marker, 1)

js_marker = '</script>'
js = '''
// ===== DREAM MEMORY MANAGER =====
async function toggleMemoryManager(){
  const panel = document.getElementById('memoryPanel');
  panel.style.display = panel.style.display === 'none' ? 'block' : 'none';
  if(panel.style.display === 'block') await loadDreamMemories();
}

async function loadDreamMemories(){
  const list = document.getElementById('memoryList');
  list.textContent = 'Loading memories...';
  try {
    const response = await fetch('/memories');
    const data = await response.json();
    list.innerHTML = '';

    if(!data.memories || data.memories.length === 0){
      list.textContent = 'No saved memories yet.';
      return;
    }

    data.memories.forEach(memory => {
      const item = document.createElement('div');
      item.style.cssText = 'padding:10px;margin:8px 0;border:1px solid #29445b;border-radius:8px;';
      const content = document.createElement('div');
      content.textContent = '[' + memory.category + '] ' + memory.content;
      const del = document.createElement('button');
      del.textContent = '🗑️ DELETE';
      del.onclick = () => deleteDreamMemory(memory.id);
      item.append(content, del);
      list.appendChild(item);
    });
  } catch(error) {
    list.textContent = 'Could not load memories.';
  }
}

async function saveDreamMemory(){
  const content = document.getElementById('memoryContent').value.trim();
  const category = document.getElementById('memoryCategory').value.trim() || 'general';

  if(!content){
    alert('Please enter a memory first.');
    return;
  }

  const response = await fetch('/memories', {
    method:'POST',
    headers:{'Content-Type':'application/json'},
    body:JSON.stringify({content, category})
  });

  if(response.ok){
    document.getElementById('memoryContent').value = '';
    await loadDreamMemories();
  } else {
    alert('Could not save memory.');
  }
}

async function deleteDreamMemory(id){
  if(!confirm('Delete this saved memory?')) return;

  const response = await fetch('/memories/' + id, {method:'DELETE'});
  if(response.ok) await loadDreamMemories();
  else alert('Could not delete memory.');
}

'''

if 'function toggleMemoryManager()' not in s:
    if js_marker not in s:
        raise SystemExit("Closing script marker not found")
    s = s.replace(js_marker, js + js_marker, 1)

p.write_text(s)
print("DREAM Memory Manager UI added!")
