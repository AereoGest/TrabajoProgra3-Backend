package com.example.aereopuerto.service;

import com.example.aereopuerto.model.Aeropuerto;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Catálogo offline de coordenadas geográficas (latitud, longitud) para aeropuertos comerciales
 * por código IATA y respaldo por nombre de ciudad normalizado.
 * Permite calcular distancias geodésicas sin depender de APIs externas de pago.
 */
public final class CatalogoCoordenadasAeropuertos {

    public record Coordenadas(double latitud, double longitud) {}

    private static final Map<String, Coordenadas> POR_IATA = new HashMap<>();
    private static final Map<String, Coordenadas> POR_CIUDAD = new HashMap<>();

    static {
        // ── Argentina ──
        reg("EZE", -34.8222, -58.5358, "buenos aires", "ezeiza");
        reg("AEP", -34.5592, -58.4156);
        reg("COR", -31.3236, -64.2080, "cordoba");
        reg("MDZ", -32.8317, -68.7929, "mendoza");
        reg("BRC", -41.1512, -71.1575, "bariloche", "san carlos de bariloche");
        reg("IGR", -25.7373, -54.4734, "iguazu", "puerto iguazu");
        reg("USH", -54.8433, -68.2958, "ushuaia");
        reg("SLA", -24.8560, -65.4862, "salta");
        reg("ROS", -32.9036, -60.7850, "rosario");
        reg("NQN", -38.9490, -68.1557, "neuquen");
        reg("TUC", -26.8409, -65.1049, "tucuman", "san miguel de tucuman");
        reg("FTE", -50.2803, -72.0531, "el calafate", "calafate");
        reg("MDQ", -37.9342, -57.5733, "mar del plata");
        reg("JUJ", -24.3928, -65.0978, "jujuy", "san salvador de jujuy");
        reg("CRD", -45.7853, -67.4655, "comodoro rivadavia");
        reg("REL", -43.2105, -65.2703, "trelew");
        reg("PMY", -42.7592, -65.1027, "puerto madryn");
        reg("RGL", -51.6089, -69.3126, "rio gallegos");
        reg("PSS", -27.3858, -55.9707, "posadas");
        reg("CNQ", -27.4455, -58.7619, "corrientes");
        reg("RES", -27.4500, -59.0561, "resistencia");
        reg("BHI", -38.7250, -62.1693, "bahia blanca");
        reg("SFN", -31.7117, -60.8117, "santa fe");
        reg("UAQ", -31.5715, -68.4182, "san juan");
        reg("CTC", -28.5956, -65.7517, "catamarca");
        reg("IRJ", -29.3816, -66.7958, "la rioja");
        reg("LUQ", -33.2732, -66.3564, "san luis");
        reg("SDE", -27.7656, -64.3100, "santiago del estero");
        reg("FMA", -26.2127, -58.2281, "formosa");
        reg("VDM", -40.8692, -63.0004, "viedma");
        reg("CPC", -40.0754, -71.1373, "san martin de los andes", "chapelco");
        reg("EQS", -42.9080, -71.1395, "esquel");
        reg("RGA", -53.7777, -67.7494, "rio grande");
        reg("RSA", -36.5883, -64.2757, "santa rosa");

        // ── Sudamérica ──
        reg("SCL", -33.3930, -70.7858, "santiago", "santiago de chile");
        reg("MVD", -34.8384, -56.0308, "montevideo");
        reg("PDP", -34.8551, -55.0943, "punta del este");
        reg("ASU", -25.2400, -57.5191, "asuncion");
        reg("GRU", -23.4356, -46.4731, "sao paulo", "san pablo");
        reg("CGH", -23.6261, -46.6564);
        reg("GIG", -22.8090, -43.2506, "rio de janeiro");
        reg("SDU", -22.9105, -43.1631);
        reg("BSB", -15.8711, -47.9186, "brasilia");
        reg("CNF", -19.6244, -43.9719, "belo horizonte");
        reg("POA", -29.9944, -51.1714, "porto alegre");
        reg("FLN", -27.6703, -48.5525, "florianopolis");
        reg("SSA", -12.9086, -38.3225, "salvador", "salvador de bahia");
        reg("REC", -8.1264, -34.9230, "recife");
        reg("FOR", -3.7763, -38.5326, "fortaleza");
        reg("CWB", -25.5285, -49.1758, "curitiba");
        reg("IGU", -25.5962, -54.4872, "foz do iguacu", "foz de iguazu");
        reg("LIM", -12.0219, -77.1143, "lima");
        reg("CUZ", -13.5357, -71.9388, "cusco", "cuzco");
        reg("BOG", 4.7016, -74.1469, "bogota");
        reg("MDE", 6.1645, -75.4231, "medellin");
        reg("CTG", 10.4424, -75.5130, "cartagena");
        reg("UIO", -0.1292, -78.3575, "quito");
        reg("GYE", -2.1574, -79.8836, "guayaquil");
        reg("CCS", 10.6012, -66.9912, "caracas");
        reg("LPB", -16.5133, -68.1923, "la paz");
        reg("VVI", -17.6448, -63.1354, "santa cruz", "santa cruz de la sierra");

        // ── Norteamérica y Caribe ──
        reg("MIA", 25.7959, -80.2870, "miami");
        reg("JFK", 40.6413, -73.7781, "nueva york", "new york");
        reg("EWR", 40.6895, -74.1745, "newark");
        reg("LGA", 40.7769, -73.8740);
        reg("LAX", 33.9416, -118.4085, "los angeles");
        reg("SFO", 37.6213, -122.3790, "san francisco");
        reg("ORD", 41.9742, -87.9073, "chicago");
        reg("ATL", 33.6407, -84.4277, "atlanta");
        reg("DFW", 32.8998, -97.0403, "dallas");
        reg("IAH", 29.9902, -95.3368, "houston");
        reg("MCO", 28.4312, -81.3081, "orlando");
        reg("LAS", 36.0840, -115.1537, "las vegas");
        reg("BOS", 42.3656, -71.0096, "boston");
        reg("IAD", 38.9531, -77.4565, "washington");
        reg("SEA", 47.4502, -122.3088, "seattle");
        reg("DEN", 39.8561, -104.6737, "denver");
        reg("YYZ", 43.6777, -79.6248, "toronto");
        reg("YVR", 49.1967, -123.1815, "vancouver");
        reg("YUL", 45.4706, -73.7408, "montreal");
        reg("MEX", 19.4363, -99.0721, "ciudad de mexico", "mexico");
        reg("CUN", 21.0365, -86.8771, "cancun");
        reg("GDL", 20.5218, -103.3112, "guadalajara");
        reg("MTY", 25.7785, -100.1069, "monterrey");
        reg("PTY", 9.0714, -79.3835, "panama", "ciudad de panama");
        reg("SJO", 9.9939, -84.2089, "san jose");
        reg("PUJ", 18.5674, -68.3634, "punta cana");
        reg("SDQ", 18.4297, -69.6689, "santo domingo");
        reg("HAV", 22.9892, -82.4091, "la habana", "habana");
        reg("SJU", 18.4394, -66.0018, "san juan de puerto rico");

        // ── Europa ──
        reg("MAD", 40.4983, -3.5676, "madrid");
        reg("BCN", 41.2974, 2.0833, "barcelona");
        reg("FCO", 41.8003, 12.2389, "roma", "rome");
        reg("MXP", 45.6301, 8.7255, "milan", "milano");
        reg("VCE", 45.5053, 12.3519, "venecia", "venice");
        reg("CDG", 49.0097, 2.5479, "paris");
        reg("ORY", 48.7262, 2.3652);
        reg("LHR", 51.4700, -0.4543, "londres", "london");
        reg("LGW", 51.1537, -0.1821);
        reg("FRA", 50.0379, 8.5622, "frankfurt", "francfort");
        reg("MUC", 48.3537, 11.7750, "munich");
        reg("BER", 52.3667, 13.5033, "berlin");
        reg("AMS", 52.3105, 4.7683, "amsterdam");
        reg("LIS", 38.7742, -9.1342, "lisboa", "lisbon");
        reg("OPO", 41.2481, -8.6814, "oporto", "porto");
        reg("ZRH", 47.4647, 8.5492, "zurich");
        reg("GVA", 46.2381, 6.1090, "ginebra", "geneva");
        reg("VIE", 48.1103, 16.5697, "viena", "vienna");
        reg("BRU", 50.9014, 4.4844, "bruselas", "brussels");
        reg("DUB", 53.4213, -6.2701, "dublin");
        reg("ATH", 37.9364, 23.9445, "atenas", "athens");
        reg("IST", 41.2753, 28.7519, "estambul", "istanbul");
        reg("CPH", 55.6180, 12.6508, "copenhague", "copenhagen");
        reg("OSL", 60.1939, 11.1004, "oslo");
        reg("ARN", 59.6519, 17.9186, "estocolmo", "stockholm");
        reg("HEL", 60.3172, 24.9633, "helsinki");
        reg("PRG", 50.1008, 14.2600, "praga", "prague");
        reg("BUD", 47.4369, 19.2556, "budapest");
        reg("WAW", 52.1657, 20.9671, "varsovia", "warsaw");

        // ── Medio Oriente, África, Asia y Oceanía ──
        reg("DXB", 25.2532, 55.3657, "dubai");
        reg("DOH", 25.2731, 51.6081, "doha");
        reg("AUH", 24.4330, 54.6511, "abu dhabi");
        reg("TLV", 32.0055, 34.8854, "tel aviv");
        reg("CAI", 30.1219, 31.4056, "el cairo", "cairo");
        reg("JNB", -26.1392, 28.2460, "johannesburgo", "johannesburg");
        reg("CPT", -33.9648, 18.6017, "ciudad del cabo", "cape town");
        reg("CMN", 33.3675, -7.5899, "casablanca");
        reg("NRT", 35.7720, 140.3929, "tokio", "tokyo");
        reg("HND", 35.5494, 139.7798);
        reg("KIX", 34.4347, 135.2441, "osaka");
        reg("ICN", 37.4602, 126.4407, "seul", "seoul");
        reg("PEK", 40.0799, 116.6031, "pekin", "beijing");
        reg("PVG", 31.1443, 121.8083, "shanghai");
        reg("HKG", 22.3080, 113.9185, "hong kong");
        reg("SIN", 1.3644, 103.9915, "singapur", "singapore");
        reg("BKK", 13.6900, 100.7501, "bangkok");
        reg("DEL", 28.5562, 77.1000, "nueva delhi", "delhi");
        reg("BOM", 19.0896, 72.8656, "bombay", "mumbai");
        reg("SYD", -33.9399, 151.1753, "sidney", "sydney");
        reg("MEL", -37.6690, 144.8410, "melbourne");
        reg("AKL", -37.0082, 174.7850, "auckland");
    }

    private CatalogoCoordenadasAeropuertos() {}

    private static void reg(String iata, double lat, double lon, String... ciudades) {
        Coordenadas coords = new Coordenadas(lat, lon);
        POR_IATA.put(iata.toUpperCase(Locale.ROOT), coords);
        for (String ciudad : ciudades) {
            POR_CIUDAD.putIfAbsent(normalizar(ciudad), coords);
        }
    }

    /** Busca coordenadas por código IATA (prioritario) y luego por nombre de ciudad. */
    public static Optional<Coordenadas> buscarPorIataOCiudad(String codigoIata, String ciudad) {
        if (codigoIata != null && !codigoIata.isBlank()) {
            Coordenadas porIata = POR_IATA.get(codigoIata.trim().toUpperCase(Locale.ROOT));
            if (porIata != null) {
                return Optional.of(porIata);
            }
        }
        if (ciudad != null && !ciudad.isBlank()) {
            Coordenadas porCiudad = POR_CIUDAD.get(normalizar(ciudad));
            if (porCiudad != null) {
                return Optional.of(porCiudad);
            }
        }
        return Optional.empty();
    }

    /**
     * Resuelve coordenadas efectivas para un aeropuerto: primero usa las guardadas en BD,
     * y si no las tiene cargadas, recurre al catálogo integrado por IATA o ciudad.
     */
    public static Optional<Coordenadas> resolverPara(Aeropuerto aeropuerto) {
        if (aeropuerto == null) {
            return Optional.empty();
        }
        if (aeropuerto.getLatitud() != null && aeropuerto.getLongitud() != null) {
            return Optional.of(new Coordenadas(aeropuerto.getLatitud(), aeropuerto.getLongitud()));
        }
        return buscarPorIataOCiudad(aeropuerto.getCodigoIata(), aeropuerto.getCiudad());
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }
}
