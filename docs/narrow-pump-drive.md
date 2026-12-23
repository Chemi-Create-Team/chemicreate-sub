# Narrow pump drive

Place a standard Create shaft in a block immediately beside the narrow pumps. Its rotation axis must be parallel to the pipe axis. Supply rotation to that shaft in the normal Create way, from either end. The narrow pumps automatically show their 6-pixel mechanical belts. No belt connector item is needed.

The sides are the two columns when viewed along the pipe. For north–south and vertical pipes, shafts go on the east and west. For east–west pipes, shafts go on the north and south. The other transverse direction defines the rows. A shaft with the wrong rotation axis does not connect.

| Pump arrangement | Drive |
| --- | --- |
| One in any quadrant | Either shaft. If both are present, the pump uses its own column's shaft. |
| Two in one column | One triangular belt to that column's shaft. |
| Two in one row | Each uses a straight belt to its own shaft. |
| Two diagonally opposite | With one shaft on either side, two separate belts from it. With both shafts present, each pump uses its own side. |
| Three | Triangle on the full column, straight belt on the other column. |
| Four | Independent triangular belts on each side. |

With two shafts present, stopping one stops the pumps on its side, even if the other shaft is spinning. There is no kinetic connection through the narrow pipe block. Each pump follows the signed RPM of its assigned shaft; the wrench reverses an individual pump's fluid direction as before. Goggles show its RPM. Ordinary narrow pipe lanes do not participate in the drive.

Pumps transfer up to 250 mB per four ticks, using half the absolute RPM rounded to the nearest integer (minimum 1 mB while turning). Existing pipe grouping, wrenching, individual removal and fluid storage work as before.

The connection reads the actual Create shaft speed and does not add a separate stress load to the shaft's kinetic network. The Ponder for narrow pipes and pumps demonstrates shaft placement and operation.
