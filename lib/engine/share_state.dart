import 'dart:io' show Platform;

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

/// وضع الجهاز.
enum ShareMode { sender, receiver }

/// حالة التشغيل.
enum RunState { stopped, starting, running, error }

/// جهاز متصل بالمرسل.
@immutable
class ConnectedDevice {
  const ConnectedDevice({
    required this.name,
    required this.ip,
    required this.usedBytes,
    this.blocked = false,
    this.limitKbps = 0,
  });

  final String name;
  final String ip;
  final int usedBytes;
  final bool blocked;
  final int limitKbps;

  ConnectedDevice copyWith({bool? blocked, int? limitKbps}) => ConnectedDevice(
        name: name,
        ip: ip,
        usedBytes: usedBytes,
        blocked: blocked ?? this.blocked,
        limitKbps: limitKbps ?? this.limitKbps,
      );
}

/// حالة المشاركة الكاملة (مرسل). المحرك الأصلي يملؤها عبر القناة؛ هنا بيانات عرض حتى يُربط.
@immutable
class ShareState {
  const ShareState({
    this.mode = ShareMode.sender,
    this.run = RunState.running,
    this.ssid = 'DIRECT-wl-كرت',
    this.wifiPassword = '74291835',
    this.connectPassword = '12345678',
    this.ip = '192.168.49.1',
    this.httpPort = 8080,
    this.socksPort = 1080,
    this.pacPort = 8083,
    this.downBps = 2516582,
    this.upBps = 838860,
    this.devices = const [
      ConnectedDevice(name: 'جوال آية', ip: '192.168.49.23', usedBytes: 192937984),
      ConnectedDevice(name: 'آيفون محمد', ip: '192.168.49.41', usedBytes: 66060288),
    ],
    this.batteryOk = true,
  });

  final ShareMode mode;
  final RunState run;
  final String ssid;
  final String wifiPassword;
  final String connectPassword;
  final String ip;
  final int httpPort;
  final int socksPort;
  final int pacPort;
  final int downBps;
  final int upBps;
  final List<ConnectedDevice> devices;
  final bool batteryOk;

  String get pacUrl => 'http://$ip:$pacPort/proxy.pac';
  String get portalUrl => 'http://$ip:$pacPort/';

  /// محتوى QR لانضمام الآيفون للشبكة (معيار واي فاي القياسي).
  String get wifiQr => 'WIFI:T:WPA;S:$ssid;P:$wifiPassword;;';

  ShareState copyWith({
    ShareMode? mode,
    RunState? run,
    String? ssid,
    String? wifiPassword,
    String? connectPassword,
    List<ConnectedDevice>? devices,
  }) =>
      ShareState(
        mode: mode ?? this.mode,
        run: run ?? this.run,
        ssid: ssid ?? this.ssid,
        wifiPassword: wifiPassword ?? this.wifiPassword,
        connectPassword: connectPassword ?? this.connectPassword,
        ip: ip,
        httpPort: httpPort,
        socksPort: socksPort,
        pacPort: pacPort,
        downBps: downBps,
        upBps: upBps,
        devices: devices ?? this.devices,
        batteryOk: batteryOk,
      );
}

/// يدير حالة المشاركة. على الأندرويد يربط المحرك الأصلي عبر القناة؛ خارجه يعمل بعيّنة عرض محلية.
class ShareController extends ChangeNotifier {
  ShareController() {
    _bindEngine();
  }

  static const _method = MethodChannel('sharenet/engine');
  static const _events = EventChannel('sharenet/events');

  ShareState _state = const ShareState();
  ShareState get state => _state;

  bool get _hasEngine {
    try {
      return Platform.isAndroid;
    } catch (_) {
      return false;
    }
  }

  void _bindEngine() {
    if (!_hasEngine) return;
    try {
      _events.receiveBroadcastStream().listen(_onEvent, onError: (_) {});
    } catch (_) {}
  }

  void _onEvent(dynamic event) {
    if (event is! Map) return;
    final m = event.map((k, v) => MapEntry(k.toString(), v));
    RunState run = switch (m['run']) {
      'running' => RunState.running,
      'starting' => RunState.starting,
      'error' => RunState.error,
      _ => RunState.stopped,
    };
    final devices = (m['devices'] as List?)
            ?.whereType<Map>()
            .map((d) => ConnectedDevice(
                  name: (d['name'] ?? 'جهاز').toString(),
                  ip: (d['ip'] ?? '').toString(),
                  usedBytes: (d['usedBytes'] as num?)?.toInt() ?? 0,
                  blocked: d['blocked'] == true,
                  limitKbps: (d['limitKbps'] as num?)?.toInt() ?? 0,
                ))
            .toList() ??
        _state.devices;
    _state = ShareState(
      mode: _state.mode,
      run: run,
      ssid: (m['ssid'] ?? _state.ssid).toString(),
      wifiPassword: (m['wifiPassword'] ?? _state.wifiPassword).toString(),
      connectPassword: (m['connectPassword'] ?? _state.connectPassword).toString(),
      ip: (m['ip'] ?? _state.ip).toString(),
      httpPort: (m['httpPort'] as num?)?.toInt() ?? _state.httpPort,
      socksPort: (m['socksPort'] as num?)?.toInt() ?? _state.socksPort,
      pacPort: (m['pacPort'] as num?)?.toInt() ?? _state.pacPort,
      downBps: (m['downBps'] as num?)?.toInt() ?? 0,
      upBps: (m['upBps'] as num?)?.toInt() ?? 0,
      devices: devices,
      batteryOk: m['batteryOk'] != false,
    );
    notifyListeners();
  }

  void _set(ShareState s) {
    _state = s;
    notifyListeners();
  }

  Future<void> toggleShare() async {
    final running = _state.run == RunState.running;
    _set(_state.copyWith(run: running ? RunState.stopped : RunState.running));
    if (!_hasEngine) return;
    try {
      if (running) {
        await _method.invokeMethod('stop');
      } else {
        await _method.invokeMethod('start', {
          'name': _state.ssid.replaceFirst('DIRECT-wl-', ''),
          'wifiPassword': _state.wifiPassword,
          'connectPassword': _state.connectPassword,
        });
      }
    } catch (_) {}
  }

  void setMode(ShareMode m) => _set(_state.copyWith(mode: m));

  void kick(String ip, bool blocked) {
    _set(_state.copyWith(
      devices: _state.devices.map((d) => d.ip == ip ? d.copyWith(blocked: blocked) : d).toList(),
    ));
    if (_hasEngine) {
      try {
        _method.invokeMethod('kick', {'ip': ip, 'blocked': blocked});
      } catch (_) {}
    }
  }

  void setLimit(String ip, int kbps) {
    _set(_state.copyWith(
      devices: _state.devices.map((d) => d.ip == ip ? d.copyWith(limitKbps: kbps) : d).toList(),
    ));
    if (_hasEngine) {
      try {
        _method.invokeMethod('limit', {'ip': ip, 'kbps': kbps});
      } catch (_) {}
    }
  }

  // حالة المستقبل (جهاز يأخذ النت عبر VPN).
  bool receiverOn = false;
  bool receiverNeedsPermission = false;

  Future<void> startReceiver({String host = '192.168.49.1', int port = 1080}) async {
    if (!_hasEngine) {
      receiverOn = true;
      notifyListeners();
      return;
    }
    try {
      final r = await _method.invokeMethod('startReceiver', {'host': host, 'port': port});
      if (r == 'need_permission') {
        receiverNeedsPermission = true;
      } else {
        receiverNeedsPermission = false;
        receiverOn = true;
      }
    } catch (_) {}
    notifyListeners();
  }

  Future<void> stopReceiver() async {
    receiverOn = false;
    notifyListeners();
    if (!_hasEngine) return;
    try {
      await _method.invokeMethod('stopReceiver');
    } catch (_) {}
  }

  void saveNetwork({String? name, String? wifiPassword, String? connectPassword}) {
    _set(_state.copyWith(
      ssid: name == null || name.isEmpty ? _state.ssid : 'DIRECT-wl-$name',
      wifiPassword: wifiPassword,
      connectPassword: connectPassword,
    ));
    if (!_hasEngine) return;
    try {
      _method.invokeMethod('setConfig', {
        if (name != null && name.isNotEmpty) 'name': name,
        if (wifiPassword != null) 'wifiPassword': wifiPassword,
        if (connectPassword != null) 'connectPassword': connectPassword,
      });
    } catch (_) {}
  }
}

/// تنسيق السرعة بالعربي (أرقام تُعزل LTR في الواجهة).
String formatSpeed(int bps) {
  if (bps >= 1048576) return '${(bps / 1048576).toStringAsFixed(1)} م.ب/ث';
  return '${(bps / 1024).round()} ك.ب/ث';
}

String formatBytes(int b) {
  if (b >= 1048576) return '${(b / 1048576).toStringAsFixed(0)} م.ب';
  return '${(b / 1024).round()} ك.ب';
}
