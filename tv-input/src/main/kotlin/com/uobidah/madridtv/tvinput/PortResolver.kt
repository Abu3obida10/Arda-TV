package com.uobidah.madridtv.tvinput

/**
 * Maps HDMI port numbers to inputs. Two ports never resolve to the same input: that was the Dec 2 bug (both buttons
 * opened HDMI 1). When the TV's data does not say which input is which port, the port is Unresolved and says why; it is
 * never guessed from list order.
 */
object PortResolver {
    val PORTS = listOf(1, 2)

    fun resolve(inv: Inventory, ports: List<Int> = PORTS): Map<Int, Resolution> {
        if (inv is Inventory.NoService) return ports.associateWith { Resolution.Unresolved(it, "no TV input service") }
        val inputs = (inv as Inventory.Present).inputs.filter { it.isHdmi && it.parentId == null }
            .ifEmpty { inv.inputs.filter { it.isHdmi } }
        val found = ports.associateWith { resolveOne(it, inputs) }
        // Invariant: one input never serves two ports.
        val byInput = found.values.filterIsInstance<Resolution.Found>().groupBy { it.input.id }
        val clash = byInput.filterValues { it.size > 1 }.keys
        return found.mapValues { (p, r) ->
            if (r is Resolution.Found && r.input.id in clash) Resolution.Unresolved(p, "input ${r.input.id} matched more than one port")
            else r
        }
    }

    private fun resolveOne(port: Int, inputs: List<TvInput>): Resolution {
        val byPort = inputs.filter { it.portId == port }
        if (byPort.size == 1) return Resolution.Found(port, byPort[0], "reported port number")
        if (byPort.size > 1) return Resolution.Unresolved(port, "${byPort.size} inputs report port $port")
        val byLabel = inputs.filter { it.portId == null && labelPort(it.label) == port }
        if (byLabel.size == 1) return Resolution.Found(port, byLabel[0], "label \"${byLabel[0].label}\"")
        if (byLabel.size > 1) return Resolution.Unresolved(port, "${byLabel.size} inputs are labelled for port $port")
        return Resolution.Unresolved(port, "no HDMI input reports or is labelled port $port")
    }

    private val LABEL = Regex("""(?i)\bhdmi\s*[-_ ]?\s*([0-9])\b""")
    internal fun labelPort(label: String): Int? = LABEL.find(label)?.groupValues?.get(1)?.toInt()
}
