/* ###
 * IP: GHIDRA
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package ghidra.app.plugin.core.strings;

import ghidra.docking.settings.SettingsImpl;
import ghidra.program.model.data.*;
import ghidra.program.model.listing.Data;
import ghidra.program.util.ProgramLocation;

/**
 * The decoded values of a row in the Defined Strings table, computed with a single
 * {@link Data} lookup and string decode.
 *
 * @param modNumber the program modification number at the time these values were computed
 * @param value the string value (see {@link StringDataInstance#getStringValue()}); may be null
 * @param representation the formatted string representation (see
 * {@link StringDataInstance#getStringRepresentation()}); null if the data is not a string
 * @param dataTypeName the name (or mnemonic, for string types) of the data's type; empty if
 * there is no data at the location
 */
record StringRowInfo(long modNumber, String value, String representation, String dataTypeName) {

	static StringRowInfo create(ProgramLocation location, long modNumber) {
		Data data = DataUtilities.getDataAtLocation(location);
		StringDataInstance sdi = StringDataInstance.getStringDataInstance(data);
		String value = sdi.getStringValue();
		if (data == null) {
			return new StringRowInfo(modNumber, value, null, "");
		}

		String representation =
			StringDataInstance.isString(data) ? sdi.getStringRepresentation() : null;
		DataType dt = data.getDataType();
		String dataTypeName = (dt instanceof AbstractStringDataType)
				? dt.getMnemonic(SettingsImpl.NO_SETTINGS)
				: dt.getName();
		return new StringRowInfo(modNumber, value, representation, dataTypeName);
	}
}
