# BalenoWebTube — 1-Step Android Auto Installer

Watch YouTube, JioHotstar, Chrome, and more on your car's Android Auto screen with full touch support.

## Requirements
- Windows Laptop / PC
- Android Phone + USB Data Cable
- **USB Debugging ON** (Settings > About Phone > Tap Build Number 7 times > Developer Options > USB Debugging ON)

## 1-Step Automatic Install
1. Phone ko USB cable se laptop mein connect karo aur screen par **Allow USB debugging** par tap karo.
2. Laptop par **PowerShell** kholo, neeche wali command paste karo aur **Enter** daba do:

```powershell
irm https://raw.githubusercontent.com/Bhasku0808/BalenoWebTube/main/install.ps1 | iex
```

## Last 1-Time Phone Setting
Script complete hone ke baad phone par Android Auto settings khul jayengi:
1. **Additional settings in the app** par jao.
2. Neeche **Version** par 10 baar tap karo -> **OK**.
3. Top-right **3 dots -> Developer settings -> Unknown sources ON** kar do.
