package app.shiguang.local;
import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.*;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.util.*;
final class QR {
 static BitMatrix encode(String value)throws WriterException{
  Map<EncodeHintType,Object> hints=new EnumMap<>(EncodeHintType.class);
  hints.put(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M);
  hints.put(EncodeHintType.MARGIN,4);
  return new QRCodeWriter().encode(value,BarcodeFormat.QR_CODE,512,512,hints);
 }
 static String decode(LuminanceSource source)throws Exception{
  Map<DecodeHintType,Object> hints=new EnumMap<>(DecodeHintType.class);
  hints.put(DecodeHintType.TRY_HARDER,Boolean.TRUE);
  return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source)),hints).getText();
 }
}
