"""Single-button local desktop interface; development candidate."""
import tkinter as tk
from tkinter import filedialog,messagebox
from pathlib import Path
import threading,queue,json,datetime
from cpu_pipeline import create
from cpu_preflight import inspect

def main():
    app=tk.Tk();app.title("KARMA GENESIS")
    story=tk.Text(app,width=65,height=12);story.pack(padx=12,pady=12)
    reference=tk.StringVar();status=tk.StringVar(value="Configuration locale requise")
    tk.Button(app,text="Image de référence (facultative)",command=lambda:reference.set(filedialog.askopenfilename())).pack()
    tk.Label(app,textvariable=reference,wraplength=450).pack()
    tk.Label(app,textvariable=status,wraplength=450).pack()
    events=queue.Queue()
    resume=tk.StringVar()
    tk.Button(app,text="Reprendre une production",command=lambda:resume.set(filedialog.askdirectory())).pack()
    tk.Label(app,textvariable=resume,wraplength=450).pack()
    def start():
        brief=story.get("1.0","end").strip()
        selected=resume.get()
        if not brief and not selected:return messagebox.showerror("KARMA","Saisis une histoire.")
        ref=reference.get() or None
        button.config(state="disabled");status.set("Diagnostic et production locale…")
        def worker():
            try:
                base=Path(__file__).resolve().parent
                config=json.loads((base/"local_config.json").read_text(encoding="utf-8"))
                report=inspect(config,base)
                if report["missing"]:raise RuntimeError("Fichiers manquants : "+", ".join(report["missing"]))
                if report["status"]!="preflight_only":raise RuntimeError("Diagnostic bloquant : "+report["status"])
                if selected:
                    root=Path(selected)
                    saved=json.loads((root/"pipeline_request.json").read_text(encoding="utf-8"))
                    result=create(saved["story"],root,config,saved["reference"],saved["seconds"],saved["fps"])
                else:
                    root=base/"productions"/datetime.datetime.now().strftime("%Y%m%d-%H%M%S-%f")
                    result=create(brief,root,config,ref)
                events.put("Production technique : "+str(root)+" ; validation artistique requise.")
            except Exception as e:events.put("Production interrompue : "+str(e))
        threading.Thread(target=worker,daemon=True).start()
    button=tk.Button(app,text="CRÉER",command=start);button.pack(pady=12)
    def close():
        if str(button.cget("state"))=="disabled":
            messagebox.showwarning("KARMA","Production en cours. Attends sa fin avant de fermer.")
            return
        app.destroy()
    app.protocol("WM_DELETE_WINDOW",close)
    def poll():
        try:status.set(events.get_nowait());button.config(state="normal")
        except queue.Empty:pass
        app.after(200,poll)
    poll();app.mainloop()
if __name__=="__main__":main()
