import subprocess,sys,os,time
def shot(html,png,w=1920,h=1080):
    for _ in range(4):
        subprocess.run(["google-chrome","--headless=new","--no-sandbox","--disable-gpu","--hide-scrollbars","--force-device-scale-factor=1",f"--window-size={w},{h}","--default-background-color=00000000","--virtual-time-budget=4000",f"--screenshot={png}","file://"+html],capture_output=True)
        if os.path.exists(png): return
        time.sleep(.7)
