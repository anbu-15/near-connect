import 'dart:async';
import 'dart:typed_data';
import 'package:flutter_ble_peripheral/flutter_ble_peripheral.dart';
import 'package:flutter_blue_plus/flutter_blue_plus.dart';
import '../config/app_config.dart';

class BleScanSighting {
  final String tokenHex;
  final int rssi;
  final DateTime seenAt;

  const BleScanSighting({
    required this.tokenHex,
    required this.rssi,
    required this.seenAt,
  });
}

abstract class BleTransport {
  Stream<BleScanSighting> get sightings;
  Future<void> startAdvertising(String tokenHex);
  Future<void> stopAdvertising();
  Future<void> startScanning();
  Future<void> stopScanning();
  Future<void> dispose();
}

class FlutterBleTransport implements BleTransport {
  final FlutterBlePeripheral _peripheral = FlutterBlePeripheral();
  final StreamController<BleScanSighting> _sightingController =
      StreamController<BleScanSighting>.broadcast();

  StreamSubscription<List<ScanResult>>? _scanSub;

  @override
  Stream<BleScanSighting> get sightings => _sightingController.stream;

  @override
  Future<void> startAdvertising(String tokenHex) async {
    final supported = await _peripheral.isSupported;
    if (!supported) {
      throw StateError('BLE peripheral advertising is not supported on this device.');
    }

    final tokenBytes = _hexToBytes(tokenHex);
    if (await _peripheral.isAdvertising) {
      await _peripheral.stop();
    }

    // 3B flags + 18B 128-bit serviceUuid + 10B manufacturerData (4B header + 6B token) = 31B max
    final advertiseData = AdvertiseData(
      serviceUuid: AppConfig.bleServiceUuid,
      manufacturerId: AppConfig.bleManufacturerId,
      manufacturerData: tokenBytes,
      includeDeviceName: false,
    );

    final settings = AdvertiseSettings(
      advertiseMode: AdvertiseMode.advertiseModeBalanced,
      txPowerLevel: AdvertiseTxPower.advertiseTxPowerMedium,
      connectable: false,
    );

    await _peripheral.start(
      advertiseData: advertiseData,
      advertiseSettings: settings,
    );
  }

  @override
  Future<void> stopAdvertising() async {
    try {
      if (await _peripheral.isAdvertising) {
        await _peripheral.stop();
      }
    } catch (_) {}
  }

  @override
  Future<void> startScanning() async {
    await _scanSub?.cancel();
    _scanSub = FlutterBluePlus.onScanResults.listen((results) {
      final now = DateTime.now();
      for (final result in results) {
        final rawPayload =
            result.advertisementData.manufacturerData[AppConfig.bleManufacturerId];
        if (rawPayload == null || rawPayload.length != 6) {
          continue;
        }
        final tokenHex = _bytesToHex(rawPayload);
        _sightingController.add(
          BleScanSighting(
            tokenHex: tokenHex,
            rssi: result.rssi,
            seenAt: now,
          ),
        );
      }
    });

    await FlutterBluePlus.startScan(
      withServices: [Guid(AppConfig.bleServiceUuid)],
      continuousUpdates: true,
      androidUsesFineLocation: false,
    );
  }

  @override
  Future<void> stopScanning() async {
    await _scanSub?.cancel();
    _scanSub = null;
    try {
      await FlutterBluePlus.stopScan();
    } catch (_) {}
  }

  @override
  Future<void> dispose() async {
    await stopScanning();
    await stopAdvertising();
    await _sightingController.close();
  }

  static Uint8List _hexToBytes(String hex) {
    final normalized = hex.trim().toLowerCase();
    if (normalized.length != 12) {
      throw ArgumentError('Expected 12-char hex token, got ${normalized.length}');
    }
    final bytes = Uint8List(6);
    for (var i = 0; i < 6; i++) {
      bytes[i] = int.parse(normalized.substring(i * 2, i * 2 + 2), radix: 16);
    }
    return bytes;
  }

  static String _bytesToHex(List<int> bytes) {
    final buffer = StringBuffer();
    for (final b in bytes) {
      buffer.write(b.toRadixString(16).padLeft(2, '0'));
    }
    return buffer.toString();
  }
}
