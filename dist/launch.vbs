' Eden Mod Loader - silent launcher (no black console window).
' Steam launch option:   "C:\Windows\System32\wscript.exe" "C:\EdenMods\launch.vbs" %command%
' For THIS game start only (nothing system-wide, nothing written to the game folder):
'  - points PATH at the game's own bundled Java (jre\bin) and drops other Java folders from PATH
'  - clears JAVA_HOME / JDK_HOME / JRE_HOME
'  - if EdenLoader.jar is in the game folder and edenloader=auto|on in loader.properties,
'    starts the bundled java with -javaagent:EdenModLoader.jar PLUS EdenLoader's own args
'    (so both loaders run in one process). Otherwise starts the Steam exe with
'    JAVA_TOOL_OPTIONS=-javaagent:...EdenModLoader.jar
' Everything is written to logs\launch.log. launch.bat still works if you prefer it.
Option Explicit
On Error Resume Next

Dim sh, fso, env, home, logPath, args, i, cmd, gameDir, exeName, defaultGame, jreBin, agent, reason, rc
Dim mode, combined, heapArg, javaExe, gameJar, libs, extra, entry, oldPath, newPath, dropped, parts, jto
Set sh = CreateObject("WScript.Shell")
Set fso = CreateObject("Scripting.FileSystemObject")
Set env = sh.Environment("Process")
home = fso.GetParentFolderName(WScript.ScriptFullName)
If Not fso.FolderExists(home & "\logs") Then fso.CreateFolder home & "\logs"
logPath = home & "\logs\launch.log"

Sub L(msg)
  Dim f
  Set f = fso.OpenTextFile(logPath, 8, True)
  f.WriteLine Now & " " & msg
  f.Close
End Sub

Function Q(s)
  If InStr(s, " ") > 0 Or InStr(s, vbTab) > 0 Or s = "" Then
    Q = """" & s & """"
  Else
    Q = s
  End If
End Function

Function IIf(c, a, b)
  If c Then IIf = a Else IIf = b
End Function

Function Prop(key, defaultValue)
  Dim path, ts, line, p, k, v
  Prop = defaultValue
  path = home & "\loader.properties"
  If Not fso.FileExists(path) Then Exit Function
  Set ts = fso.OpenTextFile(path, 1)
  Do While Not ts.AtEndOfStream
    line = Trim(ts.ReadLine)
    If Len(line) > 0 And Left(line, 1) <> "#" Then
      p = InStr(line, "=")
      If p > 1 Then
        k = Trim(LCase(Left(line, p - 1)))
        If k = LCase(key) Then
          v = Trim(Mid(line, p + 1))
          If Len(v) > 0 Then Prop = v
        End If
      End If
    End If
  Loop
  ts.Close
End Function

Function ReadHeapArg()
  Dim cfg, t, p, i, ch, digits, n
  ReadHeapArg = "-Xmx8G"
  cfg = sh.ExpandEnvironmentStrings("%APPDATA%") & "\EdenLoader\config.json"
  If Not fso.FileExists(cfg) Then Exit Function
  t = fso.OpenTextFile(cfg, 1).ReadAll
  p = InStr(1, LCase(t), "heap_mb")
  If p = 0 Then Exit Function
  p = InStr(p, t, ":")
  If p = 0 Then Exit Function
  digits = ""
  For i = p + 1 To Len(t)
    ch = Mid(t, i, 1)
    If ch >= "0" And ch <= "9" Then
      digits = digits & ch
    ElseIf Len(digits) > 0 Then
      Exit For
    End If
  Next
  If digits = "" Then Exit Function
  n = CLng(digits)
  If n >= 256 And n <= 65536 Then
    ReadHeapArg = "-Xmx" & n & "M"
    L "EdenLoader heap from %APPDATA%\EdenLoader\config.json: " & ReadHeapArg
  End If
End Function

Function PrepareJavaEnv()
  env("JAVA_HOME") = "" : env.Remove "JAVA_HOME"
  env("JDK_HOME") = "" : env.Remove "JDK_HOME"
  env("JRE_HOME") = "" : env.Remove "JRE_HOME"
  oldPath = sh.ExpandEnvironmentStrings("%PATH%")
  newPath = jreBin & ";" & jreBin & "\server"
  dropped = 0
  parts = Split(oldPath, ";")
  For Each entry In parts
    entry = Trim(Replace(entry, """", ""))
    If entry <> "" Then
      If fso.FileExists(entry & "\java.dll") Or fso.FileExists(entry & "\jvm.dll") Or fso.FileExists(entry & "\java.exe") Or fso.FileExists(entry & "\javaw.exe") Then
        dropped = dropped + 1
      Else
        newPath = newPath & ";" & entry
      End If
    End If
  Next
  env("PATH") = newPath
  L "PATH starts with " & jreBin & "; removed " & dropped & " other Java folder(s) from PATH"
End Function

Set args = WScript.Arguments
cmd = ""
For i = 0 To args.Count - 1
  cmd = cmd & IIf(i = 0, "", " ") & Q(args(i))
Next
L "launch.vbs " & cmd

defaultGame = "D:\SteamLibrary\steamapps\common\Eden Crafters"
gameDir = "" : exeName = "EdenCrafters"
If args.Count > 0 Then
  gameDir = fso.GetParentFolderName(args(0))
  exeName = fso.GetBaseName(args(0))
End If
If gameDir = "" Or Not (fso.FileExists(gameDir & "\jre\bin\server\jvm.dll") Or fso.FileExists(gameDir & "\jre32\bin\client\jvm.dll")) Then gameDir = defaultGame
L "game folder: " & gameDir

reason = ""
jreBin = gameDir & "\jre\bin"
agent = home & "\EdenModLoader.jar"
mode = LCase(Trim(Prop("edenloader", "auto")))
If mode <> "off" And mode <> "on" Then mode = "auto"
combined = False
If fso.FileExists(home & "\DISABLED") Then
  reason = "DISABLED file found, no mods, environment untouched"
ElseIf LCase(exeName) = "edencrafters32" Then
  reason = "32-bit exe / jre32 Java 8, no mods"
ElseIf Not fso.FileExists(jreBin & "\instrument.dll") Then
  reason = "no instrument.dll in " & jreBin & ", no mods"
ElseIf Not fso.FileExists(agent) Then
  reason = "EdenModLoader.jar is missing, no mods"
ElseIf InStr(agent, " ") > 0 Then
  reason = "path has spaces (" & home & "), put EdenMods at C:\EdenMods; no mods"
ElseIf mode = "off" Then
  L "edenloader=off, using the Steam exe path"
ElseIf fso.FileExists(gameDir & "\EdenLoader.jar") Then
  combined = True
ElseIf mode = "on" Then
  L "edenloader=on, but EdenLoader.jar is not in the game folder; using the Steam exe path"
End If

If reason <> "" Then
  L reason
Else
  PrepareJavaEnv
  If combined Then
    ' Combined launch: our agent on their java command. Do not also set JAVA_TOOL_OPTIONS
    ' (that would attach the agent twice). Do not write anything into the game folder.
    env("JAVA_TOOL_OPTIONS") = "" : env.Remove "JAVA_TOOL_OPTIONS"
    heapArg = ReadHeapArg()
    If fso.FileExists(jreBin & "\javaw.exe") Then
      javaExe = jreBin & "\javaw.exe"
    Else
      javaExe = jreBin & "\java.exe"
    End If
    If fso.FileExists(gameDir & "\AlchemistPGjar") Then
      gameJar = "AlchemistPGjar"
    ElseIf fso.FileExists(gameDir & "\AlchemistPG.jar") Then
      gameJar = "AlchemistPG.jar"
    Else
      gameJar = "AlchemistPGjar"
    End If
    libs = gameDir & "\libs"
    extra = ""
    If args.Count > 1 Then
      For i = 1 To args.Count - 1
        extra = extra & " " & Q(args(i))
      Next
    End If
    cmd = Q(javaExe) & " -javaagent:" & agent & " " & heapArg _
        & " -Dorg.lwjgl.librarypath=" & Q(libs) _
        & " -Djava.library.path=" & Q(libs) _
        & " -cp " & Q("EdenLoader.jar;" & gameJar) _
        & " net.eden.loader.EdenLoader" & extra
    L "mode: combined (EdenLoader.jar found, edenloader=" & mode & ")"
    L "combined command: " & cmd
  Else
    jto = env("JAVA_TOOL_OPTIONS")
    If jto = "" Then jto = "-javaagent:" & agent Else jto = jto & " -javaagent:" & agent
    env("JAVA_TOOL_OPTIONS") = jto
    L "mode: standalone exe"
    L "JAVA_TOOL_OPTIONS=" & jto
    If cmd = "" Then cmd = Q(gameDir & "\EdenCrafters.exe")
  End If
End If
Err.Clear

' --- start and wait (so Steam keeps counting play time)
If combined Then
  sh.CurrentDirectory = gameDir
  ' javaw: normal window (1). java.exe: hide the console (0); the game still opens its own window.
  If LCase(fso.GetBaseName(javaExe)) = "java" Then
    rc = sh.Run(cmd, 0, True)
  Else
    rc = sh.Run(cmd, 1, True)
  End If
Else
  If cmd = "" Then cmd = Q(gameDir & "\EdenCrafters.exe")
  If args.Count > 0 Then sh.CurrentDirectory = fso.GetParentFolderName(args(0)) Else sh.CurrentDirectory = gameDir
  rc = sh.Run(cmd, 1, True)
End If
If Err.Number <> 0 Then
  L "could not start the game: " & Err.Description & " (" & Err.Number & ")"
  Err.Clear
Else
  L "game exited with code " & rc
End If
WScript.Quit rc
